package com.pedidos360.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Topicos, consumer group y reintentos de Kafka (application.yml, prefijo pedidos360.kafka). */
@ConfigurationProperties(prefix = "pedidos360.kafka")
public record KafkaNamesProperties(boolean enabled, Topics topics, Retry retry, Groups groups) {

    public record Topics(String pedidos, String dlt) {}

    public record Retry(int maxAttempts, long initialBackoffMs, double multiplier, long maxBackoffMs) {}

    public record Groups(String main) {}
}
