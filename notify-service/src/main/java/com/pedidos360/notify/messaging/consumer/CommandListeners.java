package com.pedidos360.notify.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pedidos360.notify.messaging.dto.CommandEnvelope;
import com.pedidos360.notify.service.CommandProcessor;
import com.pedidos360.notify.service.NonRecoverableCommandException;
import com.pedidos360.notify.service.NotifyStats;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * CONSUMIDORES RabbitMQ: una cola por funcionalidad. Solo se ocupan de la MENSAJERIA (leer, ACK/NACK, log);
 * la logica esta en CommandProcessor.
 *
 * Politica de entrega (ACK/NACK explicitos, modo MANUAL):
 *   exito                         -> basicAck
 *   comando invalido/JSON roto    -> basicNack(requeue=false)  => RabbitMQ lo manda a la DLQ por cmd.dead.dlx
 *   fallo transitorio, 1er intento-> basicNack(requeue=true)   => se reintenta una vez
 *   fallo transitorio, 2do intento-> basicNack(requeue=false)  => DLQ
 */
@Component
public class CommandListeners {

    private static final Logger log = LoggerFactory.getLogger(CommandListeners.class);

    private enum Outcome { ACK, REQUEUE, DEAD_LETTER }

    private final ObjectMapper objectMapper;
    private final CommandProcessor processor;
    private final NotifyStats stats;

    public CommandListeners(ObjectMapper objectMapper, CommandProcessor processor, NotifyStats stats) {
        this.objectMapper = objectMapper;
        this.processor = processor;
        this.stats = stats;
    }

    @RabbitListener(queues = "${pedidos360.rabbit.queues.email}")
    public void onEmail(Message message, Channel channel) throws IOException {
        handle(CommandEnvelope.EMAIL_SEND, "q.cmd.email", message, channel);
    }

    @RabbitListener(queues = "${pedidos360.rabbit.queues.kitchen}")
    public void onKitchen(Message message, Channel channel) throws IOException {
        handle(CommandEnvelope.KITCHEN_TICKET, "q.cmd.kitchen", message, channel);
    }

    @RabbitListener(queues = "${pedidos360.rabbit.queues.invoice}")
    public void onInvoice(Message message, Channel channel) throws IOException {
        handle(CommandEnvelope.INVOICE_GEN, "q.cmd.invoice", message, channel);
    }

    private void handle(String expectedType, String queue, Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        boolean redelivered = message.getMessageProperties().isRedelivered();
        Outcome outcome;

        try {
            CommandEnvelope cmd = objectMapper.readValue(message.getBody(), CommandEnvelope.class);
            log.info("RabbitMQ recibido queue={} type={} eventId={} pedido={} redelivered={}",
                    queue, cmd.type(), cmd.eventId(), cmd.correlationId(), redelivered);
            processor.process(expectedType, cmd);
            outcome = Outcome.ACK;
        } catch (NonRecoverableCommandException | IOException invalid) {
            log.error("Comando INVALIDO en {} -> DLQ (sin reintentos): {}", queue, invalid.getMessage());
            outcome = Outcome.DEAD_LETTER;
        } catch (Exception transientError) {
            if (redelivered) {
                log.error("Fallo en {} tras reintento -> DLQ: {}", queue, transientError.getMessage());
                outcome = Outcome.DEAD_LETTER;
            } else {
                log.warn("Fallo transitorio en {}: se reintenta una vez ({})", queue, transientError.getMessage());
                outcome = Outcome.REQUEUE;
            }
        }

        switch (outcome) {
            case ACK -> {
                channel.basicAck(tag, false);
                stats.processed(queue);
            }
            case REQUEUE -> {
                channel.basicNack(tag, false, true);
                stats.retried(queue);
            }
            case DEAD_LETTER -> {
                channel.basicNack(tag, false, false);
                stats.deadLettered(queue);
            }
        }
    }
}
