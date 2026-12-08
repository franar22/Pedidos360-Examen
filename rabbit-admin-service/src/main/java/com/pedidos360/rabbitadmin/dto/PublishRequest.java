package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Publica un mensaje de prueba (util para demostrar el enrutamiento y las DLQ). El payload viaja tal cual. */
public record PublishRequest(
        @NotBlank(message = "El exchange es obligatorio") String exchange,
        @NotNull(message = "La routing key es obligatoria") String routingKey,
        @NotBlank(message = "El payload es obligatorio") String payload) {
}
