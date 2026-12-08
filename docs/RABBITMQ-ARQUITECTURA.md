# RabbitMQ en Pedidos360

## 1. Clúster de 2 nodos (Docker Compose)
`infra/rabbitmq/docker-compose.rabbitmq.yml` levanta **rabbit1** y **rabbit2** con la misma cookie de Erlang. Se unen solos
(`cluster_formation.peer_discovery_backend = classic_config` en `rabbitmq.conf`). La política `ha-all` replica cada cola `q.cmd.*`
en **ambos** nodos: si cae uno, el otro sigue atendiendo.

```bash
docker compose -f infra/rabbitmq/docker-compose.rabbitmq.yml up -d
docker exec rabbit1 rabbitmqctl cluster_status        # Running Nodes: rabbit@rabbit1, rabbit@rabbit2
```
Management UI: `http://<host>:15672` (nodo 1) y `:15673` (nodo 2). Usuario/clave por defecto: `pedidos360` / `pedidos360`.

## 2. Topología (cargada al arrancar desde `infra/rabbitmq/definitions.json`)
| Cola principal | Para qué | DLQ |
|---|---|---|
| `q.cmd.email` | correo / push al cliente | `q.cmd.email.dlq` |
| `q.cmd.kitchen` | ticket de cocina | `q.cmd.kitchen.dlq` |
| `q.cmd.invoice` | boleta / factura | `q.cmd.invoice.dlq` |

| Exchange | Tipo | Binding → cola |
|---|---|---|
| `cmd.direct` | direct | `email.send`→email · `kitchen.ticket`→kitchen · `invoice.gen`→invoice |
| `cmd.topic` | topic | `email.*`→email · `kitchen.#`→kitchen · `invoice.*`→invoice |
| `cmd.dead.dlx` | direct (DLX) | `email.send`→email.dlq · `kitchen.ticket`→kitchen.dlq · `invoice.gen`→invoice.dlq |

Las colas principales llevan `x-dead-letter-exchange=cmd.dead.dlx` y `x-dead-letter-routing-key=<clave original>`:
un mensaje rechazado sin requeue viaja por el DLX a su DLQ.

## 3. Productor y consumidores
* **Productor** `order-service` → `RabbitCommandPublisher` (después del commit). `mandatory=true` + *publisher confirms*.
* **Consumidor** `notify-service` → `CommandListeners` (ACK/NACK manual) y `DeadLetterListeners` (log de DLQ).
* **Idempotencia**: `IdempotencyStore` ignora un `eventId` ya procesado (RabbitMQ entrega "al menos una vez").
* **Conexión al clúster**: `spring.rabbitmq.addresses=rabbit1:5672,rabbit2:5672` → si un nodo cae el cliente usa el otro.

## 4. `rabbit-admin-service` (solo ADMIN, `/api/rabbit/*`)
| Acción | Endpoint |
|---|---|
| Crear cola (con DLQ opcional) | `POST /queues` `{"name","deadLetterExchange","deadLetterRoutingKey"}` |
| Listar / ver cola / ver mensajes sin consumir | `GET /queues` · `/queues/{n}` · `/queues/{n}/messages?count=5` |
| Vaciar / eliminar cola | `DELETE /queues/{n}/contents` · `DELETE /queues/{n}` (`?force=true` si es de la topología base) |
| Crear / listar / eliminar exchange | `POST /exchanges` · `GET /exchanges` · `DELETE /exchanges/{n}` |
| Crear / listar / eliminar binding | `POST /bindings` · `GET /bindings` · `DELETE /bindings?exchange=&queue=&routingKey=` |
| Estado del clúster | `GET /cluster` |
| Recrear la topología base (idempotente) | `POST /topology/bootstrap` |
| Publicar mensaje de prueba | `POST /publish` |

Usa la Management API de **ambos** nodos con failover.

## 5. Cómo demostrar la DLQ
```bash
bash infra/rabbitmq/demo-dlq-y-tolerancia.sh      # guiado por ENTER
```
1. Publica un mensaje con JSON roto en `cmd.direct`/`email.send` → `notify-service` lo rechaza → aparece `DLQ <- mensaje NO ENTREGADO` en `docker logs notify-service`.
2. Crea un pedido con un usuario `@fail.pedidos360.test` (o publica un `EMAIL_SEND` a ese dominio): falla, se reintenta 1 vez y va a la DLQ.
3. Para **ver el mensaje quieto en la DLQ** en el Management UI: `NOTIFY_DLQ_CONSUMER_ENABLED=false` en `.env` y `docker compose up -d notify-service`.
   (O sin cambiar nada: `GET /api/rabbit/queues/q.cmd.email.dlq/messages` mientras el consumidor de DLQ esté apagado.)

## 6. Métricas / alertas recomendadas
Tasa de DLQ por cola (`GET :8085/api/notify/stats` → `deadLettered`), mensajes `ready` en cada `q.cmd.*.dlq` (alerta si > 0),
y mensajes sin confirmar (`unacked`) sostenidos en las colas principales.
