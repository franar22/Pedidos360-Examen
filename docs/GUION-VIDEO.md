# Guion de la defensa en video (5 a 10 minutos, individual)

Habla con lenguaje técnico y con hilo conductor: **identidad → API Manager → despliegue → RabbitMQ → Kafka**. Cada punto de la rúbrica de la defensa está cubierto.
Graba la pantalla con la consola de AWS abierta. Ten todo ya desplegado y un pedido de prueba creado.

| Min | Qué mostrar | Indicador de la rúbrica |
|---|---|---|
| 0:00 | Presentación + diagrama de `docs/ARQUITECTURA.md` (30 s). Regla: **RabbitMQ = comandos, Kafka = eventos** | — |
| 0:30 | **Cognito**: User Pool = *tenant*; pestaña *Users* (usuarios ADMIN/OPERADOR/CLIENTE/AUDITOR) y *Groups* | Crea un tenant y muestra usuarios (6%) |
| 1:30 | **Login en el frontend** (Amplify): botón *Iniciar sesión* → Hosted UI de Cognito → vuelve a la app. DevTools > Application: el `id_token`; pegarlo en jwt.io (claims `iss`, `aud`, `cognito:groups`). Explica *Authorization Code + OIDC* | Tenant con OAuth2/OIDC y JWT (11%) |
| 2:30 | **API Gateway**: la API `pedidos360-api` creada; *Routes* (catalog, orders, rabbit, kafka, audit, report) e *Integrations* hacia la EC2 | Instancia del API Manager (7%) · Llama a los endpoints del backend (9%) |
| 3:15 | **Authorizer JWT**: mostrar issuer/audience. `curl` sin token → **401**; con token inválido → **401**; con token válido → **200** | API Manager valida JWT (10%) |
| 3:45 | **Frontend consume vía API Gateway**: DevTools > Network con las llamadas a `https://<id>.execute-api…/api/orders` y `/api/catalog` con `Authorization: Bearer` | Expone endpoints y el frontend accede (9%) |
| 4:15 | **Despliegue**: consola EC2 (instancia running) + `docker compose ps` (todo healthy) + Amplify (app desplegada). Crear un pedido en la app | Backend y frontend desplegados e integrados (9%) |
| 5:00 | **RabbitMQ UI**: *Overview > Nodes* → **2 nodos**; `docker exec rabbit1 rabbitmqctl cluster_status` → clúster | 2 nodos (2%) · clúster (5%) |
| 5:45 | *Queues*: **3 colas + 3 DLQ**; *Exchanges*: **direct** y **topic** (+ DLX); abrir un exchange > *Bindings*. Mostrar `docker compose ps` / `docker-compose.rabbitmq.yml` | 3 colas (6%) · exchanges (5%) · docker-compose en la nube (parte del 6%) |
| 6:30 | **Demostrar DLQ**: `bash infra/rabbitmq/demo-dlq-y-tolerancia.sh` (paso A1) o `POST /api/rabbit/publish` con JSON roto → mensaje en `q.cmd.email.dlq` / log `DLQ <- mensaje NO ENTREGADO` en `notify-service` | DLQ por cola (6%) |
| 7:15 | **Kafka UI** (`:8090`, levantado con `docker-compose.kafka-ui.yml`): *Brokers* (3), *Topics* → los 2 tópicos con **3 particiones y 3 réplicas** (Settings/Partitions); *Messages* del tópico al crear un pedido; *Consumers* (lag) | Tópicos 3×3 (9%) · Kafka-ui (6%) |
| 8:30 | **Cierre técnico**: justificar decisiones (3 ZK = quórum 2/3; RF 3 + `min.insync.replicas=2` + `acks=all`; DLT en Kafka y DLQ en RabbitMQ; idempotencia; defensa en profundidad del JWT). Mencionar mejora: *Transactional Outbox* | Fundamentación |

**Consejos**: (1) ensaya con cronómetro, el máximo es 10 min; (2) deja las pestañas abiertas en orden; (3) si algo falla en vivo, muestra el log
(`docker logs <servicio>`) y explícalo — el docente evalúa que entiendas qué pasa; (4) al responder dudas, ten a mano `docs/ARQUITECTURA.md`.
