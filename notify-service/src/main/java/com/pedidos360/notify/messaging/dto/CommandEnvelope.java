package com.pedidos360.notify.messaging.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.Map;

/**
 * Copia "del lado consumidor" del ENVELOPE comun de comandos RabbitMQ que publica order-service
 * (no se comparte codigo entre microservicios). ignoreUnknown tolera campos nuevos del productor.
 *   type = EMAIL_SEND | KITCHEN_TICKET | INVOICE_GEN
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CommandEnvelope(String type,
                              String eventId,
                              Instant timestamp,
                              String traceId,
                              String correlationId,
                              Map<String, Object> payload) {

    public static final String EMAIL_SEND = "EMAIL_SEND";
    public static final String KITCHEN_TICKET = "KITCHEN_TICKET";
    public static final String INVOICE_GEN = "INVOICE_GEN";
}
