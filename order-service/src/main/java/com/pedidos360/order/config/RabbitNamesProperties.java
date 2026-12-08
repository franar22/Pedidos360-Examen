package com.pedidos360.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Nombres de exchanges y routing keys de RabbitMQ (prefijo pedidos360.rabbit en application.yml).
 * La topologia (exchanges, colas, DLQ, bindings) la crea el broker al arrancar con infra/rabbitmq/definitions.json
 * y se puede modificar en vivo con rabbit-admin-service.
 */
@ConfigurationProperties(prefix = "pedidos360.rabbit")
public record RabbitNamesProperties(boolean enabled, Exchanges exchanges, Keys keys) {

    /** direct = enrutamiento exacto | topic = enrutamiento por patron (variantes: prioridad, formato) */
    public record Exchanges(String direct, String topic) {}

    public record Keys(String email, String emailHigh, String kitchen, String invoice, String invoicePdf) {}
}
