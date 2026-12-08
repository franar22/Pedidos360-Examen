package com.pedidos360.notify.service;

import com.pedidos360.notify.config.NotifyProperties;
import com.pedidos360.notify.messaging.dto.CommandEnvelope;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommandProcessorTest {

    private final NotifyProperties props = new NotifyProperties("fail.pedidos360.test", true, 100);
    private final CommandProcessor processor = new CommandProcessor(new IdempotencyStore(props), props);

    private CommandEnvelope email(String id, String to) {
        return new CommandEnvelope(CommandEnvelope.EMAIL_SEND, id, Instant.now(), "t1", "10",
                Map.of("to", to, "orderId", 10, "status", "ACEPTADO", "total", 5000));
    }

    @Test
    void validEmailIsProcessed() {
        assertEquals(CommandProcessor.Result.PROCESSED,
                processor.process(CommandEnvelope.EMAIL_SEND, email("e1", "cliente@mail.com")));
    }

    @Test
    void duplicateEventIsIgnored() {
        processor.process(CommandEnvelope.EMAIL_SEND, email("e2", "cliente@mail.com"));
        assertEquals(CommandProcessor.Result.DUPLICATE,
                processor.process(CommandEnvelope.EMAIL_SEND, email("e2", "cliente@mail.com")));
    }

    @Test
    void wrongTypeForQueueIsNonRecoverable() {
        assertThrows(NonRecoverableCommandException.class,
                () -> processor.process(CommandEnvelope.KITCHEN_TICKET, email("e3", "cliente@mail.com")));
    }

    @Test
    void incompleteEnvelopeIsNonRecoverable() {
        CommandEnvelope broken = new CommandEnvelope(CommandEnvelope.EMAIL_SEND, null, null, null, null, null);
        assertThrows(NonRecoverableCommandException.class,
                () -> processor.process(CommandEnvelope.EMAIL_SEND, broken));
    }

    @Test
    void emailWithoutRecipientIsNonRecoverable() {
        CommandEnvelope cmd = new CommandEnvelope(CommandEnvelope.EMAIL_SEND, "e4", Instant.now(), "t", "1",
                Map.of("status", "CREADO"));
        assertThrows(NonRecoverableCommandException.class, () -> processor.process(CommandEnvelope.EMAIL_SEND, cmd));
    }

    @Test
    void failureDomainSimulatesTransientErrorAndAllowsRetry() {
        CommandEnvelope cmd = email("e5", "x@fail.pedidos360.test");
        assertThrows(IllegalStateException.class, () -> processor.process(CommandEnvelope.EMAIL_SEND, cmd));
        // el id se olvido: el reintento vuelve a ejecutarse (y vuelve a fallar) en vez de tratarse como duplicado
        assertThrows(IllegalStateException.class, () -> processor.process(CommandEnvelope.EMAIL_SEND, cmd));
    }

    @Test
    void kitchenTicketAndInvoiceAreProcessed() {
        CommandEnvelope kitchen = new CommandEnvelope(CommandEnvelope.KITCHEN_TICKET, "k1", Instant.now(), "t", "7",
                Map.of("orderId", 7, "customer", "a@b.c",
                        "items", List.of(Map.of("productName", "Pan", "quantity", 2))));
        CommandEnvelope invoice = new CommandEnvelope(CommandEnvelope.INVOICE_GEN, "i1", Instant.now(), "t", "7",
                Map.of("orderId", 7, "customer", "a@b.c", "total", 3000));
        assertEquals(CommandProcessor.Result.PROCESSED, processor.process(CommandEnvelope.KITCHEN_TICKET, kitchen));
        assertEquals(CommandProcessor.Result.PROCESSED, processor.process(CommandEnvelope.INVOICE_GEN, invoice));
    }
}
