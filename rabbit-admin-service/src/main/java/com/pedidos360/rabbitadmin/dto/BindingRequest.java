package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Enlace exchange -> cola con una routing key (direct) o un patron (topic: * = 1 palabra, # = 0..n palabras). */
public record BindingRequest(
        @NotBlank(message = "El exchange es obligatorio") String exchange,
        @NotBlank(message = "La cola es obligatoria") String queue,
        @NotNull(message = "La routing key es obligatoria (puede ser vacia solo en fanout)") String routingKey) {
}
