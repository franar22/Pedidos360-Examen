package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validQueueWithDlqIsAccepted() {
        var req = new QueueCreateRequest("q.cmd.demo", true, "classic", "cmd.dead.dlx", "demo", 60000L, 1000L);
        assertTrue(validator.validate(req).isEmpty());
    }

    @Test
    void queueNameWithSpacesAndBadTypeAreRejected() {
        var req = new QueueCreateRequest("cola con espacios", true, "raro", null, null, null, null);
        assertFalse(validator.validate(req).isEmpty());
    }

    @Test
    void exchangeTypeMustBeKnown() {
        assertTrue(validator.validate(new ExchangeCreateRequest("cmd.demo", "topic", true)).isEmpty());
        assertFalse(validator.validate(new ExchangeCreateRequest("cmd.demo", "inventado", true)).isEmpty());
    }

    @Test
    void bindingNeedsExchangeQueueAndRoutingKey() {
        assertTrue(validator.validate(new BindingRequest("cmd.direct", "q.cmd.email", "email.send")).isEmpty());
        assertFalse(validator.validate(new BindingRequest(" ", "q.cmd.email", null)).isEmpty());
    }
}
