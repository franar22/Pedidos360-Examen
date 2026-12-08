# Mapeo a las rúbricas – Evaluación Final Transversal (DSY1107)

## A. ENCARGO (código, 20 % de la EFT) – 14 indicadores

| # | Indicador (peso) | Dónde está | Cómo comprobarlo |
|---|---|---|---|
| 1 | Backend completo y sin errores (11 %) | 7 microservicios Maven (Spring Boot 3.5, Java 21) con tests: `*/src/test` | `cd <servicio> && mvn clean package` |
| 2 | Frontend completo y sin errores (9 %) | `frontend/` React + Vite + TS: Login, Dashboard por rol, Pedidos (filtro), Catálogo, **Reportes**, **Auditoría** | `cd frontend && npm ci && npm run build` (compila sin errores) |
| 3 | Frontend ↔ IDaaS, login (6 %) | `frontend/src/main.tsx` (`react-oidc-context`, Authorization Code + OIDC con Cognito), `auth/ProtectedRoute.tsx` (guard por rol), `services/apiClient.ts` (adjunta `Bearer <JWT>`) | Iniciar sesión → redirige a Cognito y vuelve con sesión |
| 4 | Backend valida JWT (6 %) | `config/SecurityConfig.java` + `CognitoGroupsConverter.java` en cada servicio (`oauth2ResourceServer.jwt`, `issuer-uri`) y `@PreAuthorize` por rol | Sin token 401; rol insuficiente 403 |
| 5 | Backend ↔ BD cloud (6 %) | Entidades/repositorios JPA + `spring.datasource` a **RDS MySQL** (`DB_URL`): `order-service`, `catalog-service`, `audit-service`, `report-service` | CRUD de pedidos/productos; tablas en RDS |
| 6 | Docker-compose clúster RabbitMQ (8 %) | `infra/rabbitmq/docker-compose.rabbitmq.yml` (+ `rabbitmq.conf`, `definitions.json`) y servicios `rabbit1/rabbit2` del `docker-compose.yml` | `docker exec rabbit1 rabbitmqctl cluster_status` |
| 7 | Microservicios ↔ colas, producen y consumen (12 %) | Productor: `order-service/.../RabbitCommandPublisher`. Consumidor: `notify-service/.../CommandListeners` (ACK/NACK manual) | Crear/aceptar pedido → logs `EMAIL`, `TICKET DE COCINA`, `BOLETA` |
| 8 | Microservicios ↔ DLQ, logean no entregados (6 %) | `definitions.json` (DLX `cmd.dead.dlx` + `q.cmd.*.dlq`), `notify-service/.../DeadLetterListeners` | `infra/rabbitmq/demo-dlq-y-tolerancia.sh` → `DLQ <- mensaje NO ENTREGADO` |
| 9 | Microservicio admin RabbitMQ (6 %) | `rabbit-admin-service` (`/api/rabbit`: crear colas/exchanges/bindings; eliminar colas/exchanges/bindings) | `docs/pruebas.http` R4–R10, Swagger `:8083/doc/swagger-ui.html` |
| 10 | Docker-compose Kafka: 3 Zookeeper + 3 brokers (15 %) | `infra/kafka/docker-compose.kafka.yml` (y reunido en el `docker-compose.yml`) | `docker compose ps` → `zookeeper1-3`, `kafka1-3`; `demo-tolerancia-fallos.sh` |
| 11 | Microservicios ↔ tópicos, producen y consumen (10 %) | Productores: `KafkaOrderPublisher` (order), `KafkaStockPublisher` (catalog). Consumidores `@KafkaListener`: `audit-service`, `report-service`, `catalog-service`, `order-service` (stock-watch). Errores → DLT | Kafka UI > Messages / Consumers |
| 12 | Microservicio admin Kafka (5 %) | `kafka-admin-service` (`/api/kafka`: crear, modificar config, aumentar particiones, eliminar tópicos; grupos y lag) | `docs/pruebas.http` K1–K4 |

Además exigido en las instrucciones: **docker-compose de Kafka-ui** → `infra/kafka/docker-compose.kafka-ui.yml`; **GitHub** → ver `docs/DESPLIEGUE-AWS.md` Parte 1;
**código del backend con buenas prácticas** → DTOs, validación, manejo global de errores, config por variables de entorno, tests.

## B. DEFENSA (video, 80 % de la EFT) – 14 indicadores

| Indicador (peso) | Qué mostrar | Dónde se configura |
|---|---|---|
| Crea instancia del API Manager (7 %) | API Gateway `pedidos360-api` | `infra/aws/03-create-api-gateway.sh` |
| Configura API Manager hacia todos los endpoints (9 %) | *Routes* + *Integrations* (catalog, orders, rabbit, kafka, audit, report) | idem |
| API Manager expone endpoints al frontend (9 %) | Network del navegador contra la URL del API | Amplify `VITE_API_URL` |
| API Manager valida JWT (10 %) | `curl` 401 sin token / token inválido, 200 con token | Authorizer `cognito-jwt` |
| Crea tenant con usuarios (6 %) | Cognito User Pool > Users / Groups | Consola Cognito |
| Tenant con OAuth2/OIDC y JWT en el frontend (11 %) | Login → `id_token` en jwt.io | App Client de Cognito |
| Despliega backend y frontend en la nube (9 %) | EC2 `docker compose ps` + Amplify | `infra/aws/deploy-all.sh` |
| 2 nodos RabbitMQ (2 %) | UI `:15672` Overview > Nodes | `infra/rabbitmq` |
| Clúster RabbitMQ (5 %) | `rabbitmqctl cluster_status` | `rabbitmq.conf` |
| 3 colas (6 %) | UI Queues: `q.cmd.email/kitchen/invoice` | `definitions.json` |
| DLQ en cada cola (6 %) | `q.cmd.*.dlq` + demo de redirección | `definitions.json` + demo script |
| Exchanges direct y topic (5 %) | UI Exchanges: `cmd.direct`, `cmd.topic` + bindings | `definitions.json` |
| 2 tópicos, 3 particiones y 3 réplicas (9 %) | Kafka UI > Topics | `infra/kafka/create-topics.sh` |
| Kafka-ui con docker-compose (6 %) | `:8090` brokers y tópicos | `infra/kafka/docker-compose.kafka-ui.yml` |

Guion minuto a minuto: **`docs/GUION-VIDEO.md`**.

## C. Decisiones que debes conocer (te las pueden preguntar)
* **IDaaS = Amazon Cognito** (no Azure AD/MSAL): se pidió *solo AWS*. El flujo es el mismo (OAuth 2.0 Authorization Code + OIDC, JWT, roles por grupo).
* **Frontend = React** (el del proyecto Kafka que ya funcionaba), no Angular: las rúbricas no exigen un framework.
* **BD = RDS MySQL** en lugar de Oracle: es base de datos cloud de AWS y ya la tenías.
* El caso menciona un `ms-pedidos360-bff`: aquí el rol de enrutar lo cumple **API Gateway** directamente a cada microservicio.
