package com.pedidos360.order.messaging.rabbit.publisher;

import com.pedidos360.order.config.RabbitNamesProperties;
import com.pedidos360.order.event.OrderEvent;
import com.pedidos360.order.messaging.rabbit.dto.CommandEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * PRODUCTOR RabbitMQ: traduce cada OrderEvent (ya confirmado en BD) en COMANDOS de trabajo para notify-service.
 *
 *   Cualquier cambio de estado -> EMAIL_SEND      al cliente
 *        CANCELADO             -> exchange TOPIC  routing key email.send.high   (prioridad alta)
 *        resto                 -> exchange DIRECT routing key email.send
 *   ACEPTADO                   -> KITCHEN_TICKET   exchange DIRECT kitchen.ticket
 *   ENTREGADO                  -> INVOICE_GEN      exchange TOPIC  invoice.gen.pdf (variante de formato)
 *   DESPACHADO                 -> INVOICE_GEN      exchange DIRECT invoice.gen
 *
 * Se envia DESPUES del commit (nunca sale un comando de un pedido que no se guardo) y un fallo de RabbitMQ
 * no rompe el negocio: se registra en el log y el pedido queda guardado.
 */
@Component
@ConditionalOnProperty(prefix = "pedidos360.rabbit", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitCommandPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitCommandPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final RabbitNamesProperties names;

    public RabbitCommandPublisher(RabbitTemplate rabbitTemplate, RabbitNamesProperties names) {
        this.rabbitTemplate = rabbitTemplate;
        this.names = names;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderEvent(OrderEvent event) {
        String status = event.status();
        String traceId = UUID.randomUUID().toString();

        // 1) Email al cliente (siempre)
        if ("CANCELADO".equals(status)) {
            send(names.exchanges().topic(), names.keys().emailHigh(),
                    envelope(CommandEnvelope.EMAIL_SEND, event, traceId, emailPayload(event)));
        } else {
            send(names.exchanges().direct(), names.keys().email(),
                    envelope(CommandEnvelope.EMAIL_SEND, event, traceId, emailPayload(event)));
        }

        // 2) Ticket para la cocina al aceptar
        if ("ACEPTADO".equals(status)) {
            send(names.exchanges().direct(), names.keys().kitchen(),
                    envelope(CommandEnvelope.KITCHEN_TICKET, event, traceId, ticketPayload(event)));
        }

        // 3) Boleta al despachar (direct) y version PDF al entregar (topic)
        if ("DESPACHADO".equals(status)) {
            send(names.exchanges().direct(), names.keys().invoice(),
                    envelope(CommandEnvelope.INVOICE_GEN, event, traceId, invoicePayload(event)));
        } else if ("ENTREGADO".equals(status)) {
            send(names.exchanges().topic(), names.keys().invoicePdf(),
                    envelope(CommandEnvelope.INVOICE_GEN, event, traceId, invoicePayload(event)));
        }
    }

    private void send(String exchange, String routingKey, CommandEnvelope envelope) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, envelope, new CorrelationData(envelope.eventId()));
            log.info("RabbitMQ publicado exchange={} routingKey={} type={} eventId={} pedido={}",
                    exchange, routingKey, envelope.type(), envelope.eventId(), envelope.correlationId());
        } catch (Exception ex) {
            log.error("RabbitMQ: no se pudo publicar exchange={} routingKey={} type={} (el pedido igual quedo guardado)",
                    exchange, routingKey, envelope.type(), ex);
        }
    }

    private CommandEnvelope envelope(String type, OrderEvent event, String traceId, Map<String, Object> payload) {
        return new CommandEnvelope(type, UUID.randomUUID().toString(), Instant.now(), traceId,
                String.valueOf(event.orderId()), payload);
    }

    private Map<String, Object> emailPayload(OrderEvent event) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("to", event.customerEmail());
        p.put("orderId", event.orderId());
        p.put("status", event.status());
        p.put("total", event.total());
        return p;
    }

    private Map<String, Object> ticketPayload(OrderEvent event) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("orderId", event.orderId());
        p.put("customer", event.customerEmail());
        p.put("items", event.items());
        p.put("total", event.total());
        return p;
    }

    private Map<String, Object> invoicePayload(OrderEvent event) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("orderId", event.orderId());
        p.put("customer", event.customerEmail());
        p.put("items", event.items());
        p.put("total", event.total());
        p.put("issuedAt", Instant.now().toString());
        return p;
    }
}
