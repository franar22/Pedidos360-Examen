package com.pedidos360.order.messaging.rabbit.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.Map;

/**
 * ENVELOPE comun de TODOS los comandos que viajan por RabbitMQ (buena practica del caso Pedidos360):
 *   type           que hay que hacer (EMAIL_SEND, KITCHEN_TICKET, INVOICE_GEN)
 *   eventId        id unico del comando -> idempotencia en el consumidor (un duplicado no repite el efecto)
 *   timestamp      cuando se emitio
 *   traceId        id de la traza completa (un mismo pedido/accion)
 *   correlationId  id del pedido al que pertenece
 *   payload        datos minimos del comando
 * El consumidor (notify-service) tiene su propia copia de este DTO: no se comparte codigo entre microservicios.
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
