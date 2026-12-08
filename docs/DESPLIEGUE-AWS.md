# Despliegue en AWS (solo AWS: Cognito + API Gateway + EC2 + RDS + Amplify)

Región `us-east-1`. Todo corre con `docker compose` en **una EC2** (Kafka ×6 contenedores, RabbitMQ ×2, Kafka UI y 7 microservicios).
Tipo recomendado: **t3.xlarge** (16 GB). Con t3.large (8 GB) los contenedores se reinician por falta de RAM.

| Componente | Servicio AWS |
|---|---|
| IDaaS (usuarios, login OAuth2/OIDC, JWT) | **Cognito User Pool** |
| API Manager (valida JWT, enruta a los backends) | **API Gateway HTTP API** + authorizer JWT |
| Backend, Kafka, RabbitMQ, Kafka UI | **EC2** + Docker Compose |
| Base de datos cloud | **RDS MySQL** |
| Frontend | **Amplify Hosting** |

---
## PARTE 0 · Borrar lo que ya tienes arriba

Haz esto **antes** de desplegar para que no choquen nombres de contenedores, rutas ni puertos.

| Qué | Cómo | ¿Borrar? |
|---|---|---|
| **EC2 anterior** | Si vas a reutilizarla: `ssh` → `cd <carpeta vieja> && docker compose down -v` (el `-v` borra volúmenes) → `docker system prune -af`. Si prefieres empezar limpio: EC2 → Instances → *Terminate* (y *Release* la Elastic IP si tenía) | Sí |
| **API Gateway `pedidos360-api`** | API Gateway → seleccionar → *Delete*. O al desplegar con el script: `RECREATE_API=true` | Sí (tiene las rutas viejas y no tiene `/api/rabbit`, `/api/audit`, `/api/report`) |
| **Lambdas / SNS / SQS / S3 de pruebas anteriores** | Consolas de Lambda, SNS, SQS y S3 → eliminar lo de Pedidos360 | Sí (ya no se usan) |
| **RDS** | **Conserva la instancia** (ahorra ~10 min y es la misma). Opcional, base limpia: `mysql -h <endpoint> -u admin -p -e "DROP DATABASE IF EXISTS db_catalog; DROP DATABASE IF EXISTS db_orders; DROP DATABASE IF EXISTS db_pedidos360;"` — los servicios recrean las tablas solos | No (limpiar opcional) |
| **Cognito User Pool** | **Conserva** (usuarios, grupos y App Client). Solo agregas el grupo `AUDITOR` (Parte 2) | No |
| **Amplify** | Conserva la app; solo cambia el repo/rama o sube el código nuevo al mismo repo (Parte 6) | No |
| **Security Group** | Se reutiliza (`pedidos360-sg`); el script agrega los puertos nuevos | No |

---
## PARTE 1 · Subir el proyecto a GitHub
```bash
cd Pedidos360-Examen
git init && git add . && git commit -m "Pedidos360 EFT: Kafka + RabbitMQ + Cognito + API Gateway"
git branch -M main
git remote add origin https://github.com/<TU_USUARIO>/Pedidos360-Examen.git
git push -u origin main
```
`.gitignore` ya excluye `.env`, `target/` y `node_modules/`. **Nunca subas el `.env`.**
(Para reutilizar el repo antiguo: bórralo todo, copia este contenido y `git push --force`.)

## PARTE 2 · Cognito: agrega el grupo AUDITOR
Cognito → User pools → tu pool → *Groups* → *Create group*: `AUDITOR`. Asegúrate de tener grupos `ADMIN`, `OPERADOR`, `CLIENTE` y al menos
un usuario en cada uno (para la defensa: *"existen usuarios registrados"*). Los nombres de grupo deben ir en MAYÚSCULAS.
Tu App Client debe tener: flujo *Authorization code grant*, scopes `openid email phone`, y como *Callback/Sign-out URL* la URL de Amplify **y** `http://localhost:5173`.

## PARTE 3 · Despliegue automático (CloudShell, recomendado)
Con el Learner Lab iniciado (*Start Lab*), abre **CloudShell** desde esa consola:
```bash
git clone https://github.com/<TU_USUARIO>/Pedidos360-Examen.git && cd Pedidos360-Examen
export REPO_URL=https://github.com/<TU_USUARIO>/Pedidos360-Examen.git
export FRONTEND_ORIGIN=https://main.dXXXXXXXX.amplifyapp.com      # URL de tu Amplify
export DB_HOST=<endpoint de tu RDS>                                # si no es el de por defecto
export COGNITO_POOL=us-east-1_XXXXXXXXX COGNITO_CLIENT_ID=<app client id>
export RECREATE_API=true                                           # borra y recrea el API Gateway viejo
# export GITHUB_TOKEN=ghp_...   (solo si el repo es privado)   MY_IP=x.x.x.x (restringe 22/8090/15672)
bash infra/aws/deploy-all.sh
```
Hace: Security Group → enciende RDS → crea la EC2 t3.xlarge (instala Docker, clona el repo, crea `.env`, `docker compose up -d --build`)
→ espera a los servicios (8-15 min la primera vez) → crea el API Gateway con authorizer JWT y las 6 rutas → actualiza Amplify.

## PARTE 4 · Despliegue manual (si prefieres controlar cada paso)
1. **EC2**: Amazon Linux 2023, **t3.xlarge**, disco **≥ 30 GB**, key pair.
2. **Security Group** (`SG_ID=sg-… MY_IP=x.x.x.x bash infra/aws/05-security-group-ports.sh`):
   * abiertos: `8081 8082 8083 8084 8086 8087` (API Gateway no tiene IP fija);
   * **solo tu IP**: `22`, `8090` (Kafka UI), `15672`/`15673` (RabbitMQ UI) — no tienen MFA;
   * `8085` (notify) **cerrado**: es solo consumidor.
   * En el SG del **RDS**: permitir `3306` desde el SG de la EC2.
3. En la EC2: `bash infra/aws/00-ec2-bootstrap.sh`, cierra y abre la sesión SSH, `git clone` del repo.
4. `cp .env.example .env` y edita:
   ```
   COMPOSE_PROFILES=                  # vacío: no levanta el MySQL local
   DB_HOST=<endpoint de tu RDS>
   DB_USER=admin
   DB_PASSWORD=<password de RDS>
   COGNITO_ISSUER_URI=https://cognito-idp.us-east-1.amazonaws.com/<POOL_ID>
   CORS_ALLOWED_ORIGINS=http://localhost:5173,<URL de Amplify>
   KAFKA_EXTERNAL_HOST=<IP elástica o DNS público de la EC2>
   ```
5. `docker compose up -d --build` (si se queda sin RAM al compilar: `COMPOSE_PARALLEL_LIMIT=2 docker compose build` y luego `up -d`).
6. **API Gateway**:
   ```bash
   EC2_HOST=ec2-xx-xx.compute-1.amazonaws.com FRONTEND_ORIGIN=https://main.dXXXX.amplifyapp.com \
   COGNITO_ISSUER=https://cognito-idp.us-east-1.amazonaws.com/<POOL_ID> COGNITO_CLIENT_ID=<app client id> \
   bash infra/aws/03-create-api-gateway.sh
   ```
   Imprime la URL del API (`https://<id>.execute-api.us-east-1.amazonaws.com`).

## PARTE 5 · Verificar (todo debe cumplirse antes de grabar el video)
```bash
docker compose ps                                              # todo healthy; kafka-init en "Exited (0)" es normal
docker exec rabbit1 rabbitmqctl cluster_status                 # 2 nodos en Running Nodes
curl -i https://<API>/api/orders                               # sin token -> 401
curl -i https://<API>/api/orders/health                        # 200 (publico)
curl -i -H "Authorization: Bearer <JWT>" https://<API>/api/orders   # 200
```
* Kafka UI `http://<ip-ec2>:8090` → 3 brokers; tópicos `pedidos360.pedidos.eventos` y `pedidos360.inventario.eventos` con **3 particiones y 3 réplicas**.
* RabbitMQ UI `http://<ip-ec2>:15672` → *Overview > Nodes*: 2 nodos; *Queues*: 3 colas + 3 DLQ; *Exchanges*: `cmd.direct` (direct), `cmd.topic` (topic), `cmd.dead.dlx`.

## PARTE 6 · Frontend en Amplify
Amplify → tu app → *Hosting* → conecta el repositorio/rama nuevos (o reutiliza el existente con el código subido) y en
*Environment variables*:
```
VITE_API_URL=https://<id>.execute-api.us-east-1.amazonaws.com      (sin /api al final)
VITE_COGNITO_AUTHORITY=https://cognito-idp.us-east-1.amazonaws.com/<POOL_ID>
VITE_COGNITO_CLIENT_ID=<app client id>
```
El repo es un monorepo (frontend en `frontend/`): Amplify detecta el `amplify.yml` de la raíz (`appRoot: frontend`). Si te pregunta,
marca *"My app is a monorepo"* con la carpeta `frontend`. *Redeploy*. Luego agrega la URL de Amplify como *Callback URL* en el App Client de Cognito.

## Troubleshooting
| Síntoma | Causa / solución |
|---|---|
| Contenedores Kafka/Java se reinician | Falta de RAM: usa t3.xlarge; espera 1-2 min a que los Zookeeper estén *healthy* |
| `rabbit2` no se une al clúster | `docker compose down -v` (borra los volúmenes con otra cookie) y `up -d`; las dos cookies deben ser iguales |
| `kafka-init` sale con error | Brokers no listos: `docker compose up -d kafka-init` |
| Servicio Java se reinicia | `docker logs <servicio>`; suele ser `DB_PASSWORD` o el SG de RDS sin 3306 desde la EC2 |
| 401 con token válido | `Audience`/`Issuer` del authorizer ≠ tu App Client. El frontend envía el **id_token** |
| 403 en `/api/rabbit` `/api/kafka` `/api/report` | Falta el grupo **ADMIN** (en `/api/audit`: ADMIN o AUDITOR). Cierra sesión y vuelve a entrar para renovar el token |
| El pedido se crea pero no hay correo en el log | `docker logs notify-service`; revisa que `q.cmd.email` tenga consumidor en el UI de RabbitMQ |
| Reportes vacíos | Aún no hay pedidos, o `report-service` sin Kafka: `docker logs report-service` |
| Kafka UI / RabbitMQ UI no cargan | El SG solo permite la IP de cuando lo abriste: tu IP cambió |

## Costos
Detén la **EC2** (*Stop*) y el **RDS** al terminar cada sesión. Una t3.xlarge cuesta el doble que una t3.large.
