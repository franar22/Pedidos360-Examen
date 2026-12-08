package com.pedidos360.notify.messaging.consumer;

import com.pedidos360.notify.service.NotifyStats;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * CONSUMIDORES DE LAS DLQ: registran en el log cada mensaje NO ENTREGADO (carta muerta) con su causa.
 * RabbitMQ agrega el header "x-death" con la cola de origen, el motivo (rejected, expired, maxlen) y el conteo.
 * Con NOTIFY_DLQ_CONSUMER_ENABLED=false estos listeners no arrancan y los mensajes quedan en la DLQ para
 * verlos en el Management UI.
 */
@Component
public class DeadLetterListeners {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterListeners.class);

    private final NotifyStats stats;

    public DeadLetterListeners(NotifyStats stats) {
        this.stats = stats;
    }

    @RabbitListener(queues = "${pedidos360.rabbit.dlqs.email}",
            autoStartup = "${pedidos360.notify.dlq-consumer-enabled:true}")
    public void onEmailDlq(Message message, Channel channel) throws IOException {
        record("q.cmd.email.dlq", message, channel);
    }

    @RabbitListener(queues = "${pedidos360.rabbit.dlqs.kitchen}",
            autoStartup = "${pedidos360.notify.dlq-consumer-enabled:true}")
    public void onKitchenDlq(Message message, Channel channel) throws IOException {
        record("q.cmd.kitchen.dlq", message, channel);
    }

    @RabbitListener(queues = "${pedidos360.rabbit.dlqs.invoice}",
            autoStartup = "${pedidos360.notify.dlq-consumer-enabled:true}")
    public void onInvoiceDlq(Message message, Channel channel) throws IOException {
        record("q.cmd.invoice.dlq", message, channel);
    }

    private void record(String dlq, Message message, Channel channel) throws IOException {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        String originalQueue = "desconocida";
        String reason = "desconocido";

        Object xDeath = message.getMessageProperties().getHeaders().get("x-death");
        if (xDeath instanceof List<?> deaths && !deaths.isEmpty() && deaths.get(0) instanceof Map<?, ?> first) {
            originalQueue = String.valueOf(first.get("queue"));
            reason = String.valueOf(first.get("reason"));
        }

        log.error("DLQ <- mensaje NO ENTREGADO dlq={} colaOrigen={} motivo={} routingKey={} cuerpo={}",
                dlq, originalQueue, reason, message.getMessageProperties().getReceivedRoutingKey(), body);
        stats.recordDeadLetter(dlq, originalQueue, reason, body);

        channel.basicAck(message.getMessageProperties().getDeliveryTag(), false);
    }
}
