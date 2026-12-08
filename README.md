# Pedidos360 – Evaluación Final Transversal (DSY1107 · Desarrollo Cloud Native I)

Plataforma cloud-native de pedidos y despacho para PyMEs. **Solo AWS**: Cognito (IDaaS) · API Gateway (API Manager) · EC2 + Docker Compose ·
RDS MySQL · Amplify. Mensajería con **RabbitMQ** (comandos, clúster de 2 nodos, DLQ) y **Kafka** (eventos, 3 Zookeeper + 3 brokers, DLT).

```
Amplify (React) ─login OIDC─▶ Cognito (JWT) ─Bearer─▶ API Gateway (authorizer JWT)
   /api/catalog :8081 · /api/orders :8082 · /api/rabbit :8083 · /api/kafka :8084 · /api/audit :8086 · /api/report :8087
catalog ◀REST─ order ──comandos──▶ RabbitMQ (rabbit1+rabbit2) ──▶ notify :8085 (email · cocina · boleta · log de DLQ)
                 └────eventos────▶ Kafka (3 ZK + 3 brokers)    ──▶ audit (timeline) · report (KPIs) · catalog (demanda)
```
Detalle y flujos: **[docs/ARQUITECTURA.md](docs/ARQUITECTURA.md)** · RabbitMQ: **[docs/RABBITMQ-ARQUITECTURA.md](docs/RABBITMQ-ARQUITECTURA.md)** ·
Kafka: **[docs/KAFKA-ARQUITECTURA.md](docs/KAFKA-ARQUITECTURA.md)**.

## Microservicios
| Servicio | Puerto | Qué hace |
|---|---|---|
| `catalog-service` | 8081 | Productos y stock (reserva atómica), analítica de demanda (Kafka Streams) |
| `order-service` | 8082 | Pedidos y máquina de estados. Productor Kafka (eventos) y RabbitMQ (comandos) |
| `rabbit-admin-service` | 8083 | Crea/lista/elimina colas, exchanges y bindings; estado del clúster (ADMIN) |
| `kafka-admin-service` | 8084 | Crea/modifica/elimina tópicos y configuración; grupos y lag (ADMIN) |
| `notify-service` | 8085 | Consumidor RabbitMQ (email, ticket de cocina, boleta) + DLQ. No público |
| `audit-service` | 8086 | Consumidor Kafka → timeline de auditoría, solo lectura (ADMIN, AUDITOR) |
| `report-service` | 8087 | Consumidor Kafka → KPIs: ventas por hora, lead time, top productos (ADMIN) |
| `frontend/` | – | React + Vite + TS, login Cognito, roles ADMIN / OPERADOR / CLIENTE / AUDITOR |

Roles (grupos de Cognito): Admin gestiona todo · Operador cambia estados y stock · Cliente crea y sigue sus pedidos · Auditor solo lee la auditoría.

## Inicio rápido (local, solo Docker, ~12 GB de RAM)
```bash
cp .env.example .env            # Windows: copy .env.example .env  (no hace falta editar nada)
docker compose up -d --build
docker compose ps               # todo healthy; kafka-init termina en "Exited (0)" (normal)
```
| URL | Qué es |
|---|---|
| http://localhost:8090 | **Kafka UI** (brokers, tópicos, mensajes, grupos, lag) |
| http://localhost:15672 | **RabbitMQ Management** (`pedidos360` / `pedidos360`): nodos, colas, DLQ, exchanges |
| http://localhost:808x/doc/swagger-ui.html | Swagger (8081, 8082, 8083, 8084, 8086, 8087) |
| http://localhost:80xx/api/<svc>/health | Salud (público) |

Los endpoints de negocio exigen un JWT de Cognito. Pruebas: `docs/pruebas.http`.
Compose independientes: `infra/rabbitmq/docker-compose.rabbitmq.yml`, `infra/kafka/docker-compose.kafka.yml`, `infra/kafka/docker-compose.kafka-ui.yml`.
Demos para la defensa: `bash infra/rabbitmq/demo-dlq-y-tolerancia.sh` · `bash infra/kafka/demo-tolerancia-fallos.sh` · `bash infra/rabbitmq/verify-cluster.sh`.

Compilar un servicio sin Docker: `cd order-service && mvn clean package` (necesita Java 21 y Maven). Frontend: `cd frontend && npm ci && npm run dev`.

## Despliegue en AWS
Paso a paso (incluye **cómo borrar lo que ya tienes arriba**): **[docs/DESPLIEGUE-AWS.md](docs/DESPLIEGUE-AWS.md)**.
Automático: `bash infra/aws/deploy-all.sh` desde CloudShell.

## Evaluación
* Qué cumple cada indicador de la rúbrica: **[docs/MAPEO-RUBRICAS.md](docs/MAPEO-RUBRICAS.md)**
* Guion del video de defensa (5–10 min): **[docs/GUION-VIDEO.md](docs/GUION-VIDEO.md)**

## Estructura
```
Pedidos360-Examen/
├─ catalog-service/ order-service/ rabbit-admin-service/ kafka-admin-service/ notify-service/ audit-service/ report-service/
├─ frontend/                 React + Vite (Amplify)
├─ infra/  kafka/ · rabbitmq/ · aws/ · sql/
├─ docs/
├─ docker-compose.yml        todo el sistema (Kafka + RabbitMQ + 7 servicios + MySQL local opcional)
├─ amplify.yml               build del frontend en Amplify (monorepo)
└─ .env.example
```
