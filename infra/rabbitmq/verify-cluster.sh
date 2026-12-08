#!/usr/bin/env bash
# =====================================================================
# Verifica el clúster RabbitMQ (para la demo): nodos, exchanges, colas, DLQ y bindings.
#   bash infra/rabbitmq/verify-cluster.sh
# =====================================================================
set -uo pipefail
title() { echo; echo "=================== $* ==================="; }

title "1) Clúster: deben aparecer rabbit@rabbit1 y rabbit@rabbit2 en 'Running Nodes'"
docker exec rabbit1 rabbitmqctl cluster_status | sed -n '1,40p'

title "2) Exchanges (direct + topic + DLX)"
docker exec rabbit1 rabbitmqctl list_exchanges name type | grep -E "cmd\.|name"

title "3) Colas y DLQ (con su cantidad de mensajes)"
docker exec rabbit1 rabbitmqctl list_queues name messages consumers policy

title "4) Bindings"
docker exec rabbit1 rabbitmqctl list_bindings source_name destination_name routing_key | grep -E "cmd\.|source"

title "5) Politica de alta disponibilidad (ha-all)"
docker exec rabbit1 rabbitmqctl list_policies
