# Arquitectura y flujos

```
 Amplify (React) ──login OIDC──▶ Cognito (IDaaS, JWT)
      │ Bearer JWT
      ▼
 API Gateway (HTTP API, authorizer JWT Cognito)
   /api/catalog :8081   /api/orders :8082   /api/rabbit :8083   /api/kafka :8084   /api/audit :8086   /api/report :8087
      │ (cada microservicio vuelve a validar el JWT y los roles)
      ▼
 catalog ◀─REST─ order ──comandos──▶ RabbitMQ (2 nodos) ──▶ notify (email · cocina · boleta)
                   │                    └ DLQ por cola ──▶ notify (log de mensajes muertos)
                   └──eventos──▶ Kafka (3 ZK + 3 brokers) ──▶ audit (timeline) · report (KPIs) · catalog (demanda)
 Todos los servicios con BD usan RDS MySQL (una base por servicio): db_catalog · db_orders · db_audit · db_report
```

**Regla de oro**: *RabbitMQ = comandos* ("haz esto": enviar correo, imprimir ticket, generar boleta; los consume UN trabajador).
*Kafka = eventos* ("esto ocurrió": lo leen todos los interesados, a su ritmo, y se puede releer). Ninguno bloquea al core de pedidos.

| Servicio | Puerto | Rol | BD | Expuesto en API Gateway |
|---|---|---|---|---|
| catalog-service | 8081 | Productos y stock (REST) + analítica de demanda | db_catalog | `/api/catalog/*` |
| order-service | 8082 | Pedidos, máquina de estados. **Productor** Kafka (eventos) y RabbitMQ (comandos) | db_orders | `/api/orders/*` |
| rabbit-admin-service | 8083 | Administra RabbitMQ: colas, exchanges, bindings | — | `/api/rabbit/*` (ADMIN) |
| kafka-admin-service | 8084 | Administra Kafka: tópicos, configuración, grupos | — | `/api/kafka/*` (ADMIN) |
| notify-service | 8085 | **Consumidor** RabbitMQ (email, cocina, boleta) + log de DLQ | — | **No** (solo consumidor) |
| audit-service | 8086 | **Consumidor** Kafka → timeline de auditoría (solo lectura) | db_audit | `/api/audit/*` (ADMIN, AUDITOR) |
| report-service | 8087 | **Consumidor** Kafka → KPIs (solo lectura) | db_report | `/api/report/*` (ADMIN) |

## Flujo 1 – Crear pedido
1. `POST /api/orders` → API Gateway valida el JWT → `order-service` lo valida otra vez y comprueba el rol.
2. Consulta los productos a `catalog-service` (REST con el JWT reenviado) y guarda el pedido `CREADO`.
3. **Después del commit**: `KafkaOrderPublisher` publica `PedidoCreado` (clave = `orderId`) y `RabbitCommandPublisher` envía `EMAIL_SEND`.
4. La respuesta HTTP no espera a nadie. `notify-service` manda el correo; `audit-service` y `report-service` actualizan su vista.

## Flujo 2 – Cambios de estado (`PUT /api/orders/{id}/status`)
`CREADO → ACEPTADO → EN_PREPARACION → DESPACHADO → ENTREGADO` (o `CANCELADO`). No se puede despachar sin aceptar (`OrderStateMachine`).
Al **ACEPTAR**: reserva stock **síncrona** en catalog (409 si no alcanza; compensa si falla guardar).

| Estado nuevo | Comando RabbitMQ | Exchange / routing key |
|---|---|---|
| cualquiera (salvo CANCELADO) | `EMAIL_SEND` | `cmd.direct` / `email.send` → `q.cmd.email` |
| CANCELADO | `EMAIL_SEND` prioridad alta | `cmd.topic` / `email.send.high` → `q.cmd.email` (patrón `email.*`) |
| ACEPTADO | `KITCHEN_TICKET` | `cmd.direct` / `kitchen.ticket` → `q.cmd.kitchen` |
| DESPACHADO | `INVOICE_GEN` | `cmd.direct` / `invoice.gen` → `q.cmd.invoice` |
| ENTREGADO | `INVOICE_GEN` (PDF) | `cmd.topic` / `invoice.gen.pdf` → `q.cmd.invoice` (patrón `invoice.*`) |

Además cada cambio publica `PedidoEstadoCambiado` en Kafka con el **actor** (usuario del JWT) → auditoría.

## Contratos
* **Evento Kafka** `OrderEvent` (JSON): `eventId, type, version, occurredAt, orderId, customerId, customerEmail, previousStatus, status, total, items[], actorId, actorEmail`.
* **Comando RabbitMQ** `CommandEnvelope` (JSON): `type, eventId, timestamp, traceId, correlationId, payload{}`. `eventId` = idempotencia.
* Cada consumidor tiene su **propia copia** del DTO (no se comparte código entre microservicios; `ignoreUnknown` tolera campos nuevos).

## Manejo de errores
**Kafka** (`DefaultErrorHandler`): JSON/campos inválidos → `pedidos360.dlt` directo · error recuperable → 3 intentos con backoff 0,5 s → 1 s → 2 s → DLT · el offset se confirma solo tras procesar (at-least-once) · consumidores idempotentes por `eventId`.

**RabbitMQ** (ACK/NACK manuales en `notify-service`):
```
éxito ........................... basicAck
comando inválido / JSON roto .... basicNack(requeue=false)  → cmd.dead.dlx → q.cmd.*.dlq     (sin reintentos)
fallo transitorio, 1.er intento . basicNack(requeue=true)   → se reintenta una vez
fallo transitorio, 2.º intento .. basicNack(requeue=false)  → DLQ
```
`DeadLetterListeners` consume las 3 DLQ y deja en el log `DLQ <- mensaje NO ENTREGADO dlq=… colaOrigen=… motivo=… cuerpo=…`.

## Seguridad
Cognito (User Pool) emite el JWT; grupos = roles (`ADMIN`, `OPERADOR`, `CLIENTE`, `AUDITOR`) en el claim `cognito:groups`.
Defensa en profundidad: API Gateway (authorizer JWT: rechaza sin token / token inválido con 401) **y** cada microservicio
(`oauth2ResourceServer` + `@PreAuthorize` por rol → 403).

## Mejora de producción: Transactional Outbox
Hoy hay *dual write* (commit de BD + envío a brokers): si el proceso muere entre ambos, el mensaje se pierde. La solución es guardar
el mensaje en una tabla `outbox` dentro de la misma transacción y publicarlo con un `@Scheduled`.
