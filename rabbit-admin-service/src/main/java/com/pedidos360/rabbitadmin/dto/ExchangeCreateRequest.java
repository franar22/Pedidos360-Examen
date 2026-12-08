package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Crear un exchange: direct (clave exacta), topic (patrones * y #), fanout o headers. */
public record ExchangeCreateRequest(
        @NotBlank(message = "El nombre del exchange es obligatorio")
        @Pattern(regexp = "^[A-Za-z0-9._:-]{1,200}$", message = "Nombre de exchange invalido (letras, numeros, . _ : -)")
        String name,
        @NotBlank(message = "El tipo de exchange es obligatorio")
        @Pattern(regexp = "^(direct|topic|fanout|headers)$", message = "type debe ser direct, topic, fanout o headers")
        String type,
        Boolean durable) {
}
