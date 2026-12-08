package com.pedidos360.report.messaging.kafka;

import com.pedidos360.report.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.report.messaging.kafka.support.KafkaEventValidator;
import com.pedidos360.report.messaging.kafka.support.NonRecoverableEventException;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Un evento invalido debe rechazarse como "no recuperable" (va directo al Dead Letter Topic). */
class KafkaEventValidationTest {

    private final KafkaEventValidator validator =
            new KafkaEventValidator(Validation.buildDefaultValidatorFactory().getValidator());

    @Test
    void validEventPasses() {
        var event = new OrderEventMessage("e1", "PedidoCreado", 2, Instant.now(), 1L, "c", "c@x.cl",
                null, "CREADO", BigDecimal.ONE, List.of(), "a", "a@x.cl");
        assertSame(event, validator.requireValid(event));
    }

    @Test
    void missingFieldsAreRejected() {
        var broken = new OrderEventMessage(null, " ", 2, null, null, null, null, null, null, null, null, null, null);
        assertThrows(NonRecoverableEventException.class, () -> validator.requireValid(broken));
    }
}
