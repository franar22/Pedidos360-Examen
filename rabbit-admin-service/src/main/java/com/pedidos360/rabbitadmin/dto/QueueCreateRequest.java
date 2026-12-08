package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Crear una cola. Para que tenga DLQ se indica el exchange de cartas muertas y la routing key con que se desvian
 * (ej.: deadLetterExchange=cmd.dead.dlx, deadLetterRoutingKey=email.send).
 */
public record QueueCreateRequest(
        @NotBlank(message = "El nombre de la cola es obligatorio")
        @Pattern(regexp = "^[A-Za-z0-9._:-]{1,200}$", message = "Nombre de cola invalido (letras, numeros, . _ : -)")
        String name,
        Boolean durable,
        @Pattern(regexp = "^(classic|quorum)?$", message = "queueType debe ser classic o quorum")
        String queueType,
        String deadLetterExchange,
        String deadLetterRoutingKey,
        @Min(value = 0, message = "messageTtlMs no puede ser negativo") Long messageTtlMs,
        @Min(value = 1, message = "maxLength debe ser mayor a 0") Long maxLength) {
}
