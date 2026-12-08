#!/usr/bin/env bash
# =====================================================================
# DEMO para la presentacion (va por pasos, ENTER para continuar):
#   A) Un comando invalido termina en la DLQ  (publicado con la API de gestion de RabbitMQ)
#   B) Cae un nodo del clúster y el sistema sigue funcionando
#   bash infra/rabbitmq/demo-dlq-y-tolerancia.sh
# Variables: RABBIT_USER / RABBIT_PASSWORD (por defecto pedidos360 / pedidos360)
# =====================================================================
set -uo pipefail
U="${RABBIT_USER:-pedidos360}"; P="${RABBIT_PASSWORD:-pedidos360}"
API="http://localhost:15672/api"
pause() { echo; read -r -p ">> ENTER para continuar..." _; echo; }
title() { echo; echo "=================== $* ==================="; }
publish() {   # $1=exchange $2=routing_key $3=payload(json string escapado)
  curl -s -u "$U:$P" -H "content-type: application/json" -X POST "$API/exchanges/%2F/$1/publish" \
    -d "{\"properties\":{\"content_type\":\"application/json\"},\"routing_key\":\"$2\",\"payload\":\"$3\",\"payload_encoding\":\"string\"}"
  echo
}

title "A1) Mensaje con JSON ROTO a cmd.direct / email.send  -> notify-service lo rechaza (NACK sin requeue)"
publish "cmd.direct" "email.send" "esto-no-es-json"
sleep 3
echo "-> Mira el log:  docker logs --tail 20 notify-service   (linea 'DLQ <- mensaje NO ENTREGADO')"
pause

title "A2) Comando EMAIL_SEND de un cliente @fail.pedidos360.test -> falla, se reintenta 1 vez y va a la DLQ"
publish "cmd.direct" "email.send" "{\\\"type\\\":\\\"EMAIL_SEND\\\",\\\"eventId\\\":\\\"demo-$(date +%s)\\\",\\\"traceId\\\":\\\"t-demo\\\",\\\"correlationId\\\":\\\"0\\\",\\\"payload\\\":{\\\"to\\\":\\\"cliente@fail.pedidos360.test\\\",\\\"orderId\\\":0,\\\"status\\\":\\\"ACEPTADO\\\"}}"
sleep 3
curl -s http://localhost:8085/api/notify/stats; echo
echo "-> deadLettered por cola en notify-service. Si NOTIFY_DLQ_CONSUMER_ENABLED=false, veras el mensaje en q.cmd.email.dlq (Management UI > Queues)."
pause

title "B1) Estado de las colas con los 2 nodos arriba"
docker exec rabbit1 rabbitmqctl list_queues name messages slave_pids synchronised_slave_pids 2>/dev/null || docker exec rabbit1 rabbitmqctl list_queues name messages
pause

title "B2) Cae el nodo 2 (docker stop rabbit2): el nodo 1 sigue atendiendo, crea un pedido en la app"
docker stop rabbit2 >/dev/null; sleep 8
docker exec rabbit1 rabbitmqctl cluster_status | grep -A3 "Running Nodes"
pause

title "B3) Vuelve el nodo 2 (docker start rabbit2): se re-une al clúster y re-sincroniza"
docker start rabbit2 >/dev/null; sleep 25
docker exec rabbit1 rabbitmqctl cluster_status | grep -A3 "Running Nodes"
echo "Demo terminada."
