package com.pedidos360.order.messaging.rabbit;

import com.pedidos360.order.config.RabbitNamesProperties;
import com.pedidos360.order.event.OrderEvent;
import com.pedidos360.order.messaging.rabbit.dto.CommandEnvelope;
import com.pedidos360.order.messaging.rabbit.publisher.RabbitCommandPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/** Que comando sale a que exchange / routing key segun el estado del pedido. */
class RabbitCommandPublisherTest {

    private RabbitTemplate template;
    private RabbitCommandPublisher publisher;

    @BeforeEach
    void setUp() {
        template = mock(RabbitTemplate.class);
        RabbitNamesProperties names = new RabbitNamesProperties(true,
                new RabbitNamesProperties.Exchanges("cmd.direct", "cmd.topic"),
                new RabbitNamesProperties.Keys("email.send", "email.send.high", "kitchen.ticket",
                        "invoice.gen", "invoice.gen.pdf"));
        publisher = new RabbitCommandPublisher(template, names);
    }

    private OrderEvent event(String status) {
        return new OrderEvent("ev-1", OrderEvent.TYPE_STATUS_CHANGED, 2, Instant.now(), 10L, "c1", "cliente@mail.com",
                "CREADO", status, BigDecimal.TEN,
                List.of(new OrderEvent.Item(1L, "Pan", 2, BigDecimal.ONE)), "op1", "operador@mail.com");
    }

    private void verifySent(String exchange, String key, String type) {
        verify(template).convertAndSend(eq(exchange), eq(key),
                org.mockito.ArgumentMatchers.<Object>argThat(m -> m instanceof CommandEnvelope c && type.equals(c.type())),
                any(CorrelationData.class));
    }

    @Test
    void createdOnlySendsEmailThroughDirectExchange() {
        publisher.onOrderEvent(event("CREADO"));
        verifySent("cmd.direct", "email.send", CommandEnvelope.EMAIL_SEND);
        verifyNoMoreInteractions(template);
    }

    @Test
    void acceptedSendsEmailAndKitchenTicket() {
        publisher.onOrderEvent(event("ACEPTADO"));
        verifySent("cmd.direct", "email.send", CommandEnvelope.EMAIL_SEND);
        verifySent("cmd.direct", "kitchen.ticket", CommandEnvelope.KITCHEN_TICKET);
        verifyNoMoreInteractions(template);
    }

    @Test
    void cancelledUsesTopicExchangeWithHighPriorityKey() {
        publisher.onOrderEvent(event("CANCELADO"));
        verifySent("cmd.topic", "email.send.high", CommandEnvelope.EMAIL_SEND);
        verifyNoMoreInteractions(template);
    }

    @Test
    void dispatchedGeneratesInvoiceThroughDirect() {
        publisher.onOrderEvent(event("DESPACHADO"));
        verifySent("cmd.direct", "email.send", CommandEnvelope.EMAIL_SEND);
        verifySent("cmd.direct", "invoice.gen", CommandEnvelope.INVOICE_GEN);
    }

    @Test
    void deliveredGeneratesPdfInvoiceThroughTopic() {
        publisher.onOrderEvent(event("ENTREGADO"));
        verifySent("cmd.direct", "email.send", CommandEnvelope.EMAIL_SEND);
        verifySent("cmd.topic", "invoice.gen.pdf", CommandEnvelope.INVOICE_GEN);
    }

    @Test
    void brokerFailureDoesNotPropagate() {
        org.mockito.Mockito.doThrow(new RuntimeException("broker caido"))
                .when(template).convertAndSend(any(String.class), any(String.class), any(Object.class), any(CorrelationData.class));
        // no debe lanzar excepcion: el pedido ya esta guardado
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> publisher.onOrderEvent(event("CREADO")));
    }
}
