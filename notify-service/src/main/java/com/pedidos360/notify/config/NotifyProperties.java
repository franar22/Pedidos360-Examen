package com.pedidos360.notify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Parametros propios de notify-service (application.yml, prefijo pedidos360.notify). */
@ConfigurationProperties(prefix = "pedidos360.notify")
public record NotifyProperties(String failureEmailDomain, boolean dlqConsumerEnabled, int idempotencyCacheSize) {

    public NotifyProperties {
        if (idempotencyCacheSize <= 0) {
            idempotencyCacheSize = 10_000;
        }
        if (failureEmailDomain == null) {
            failureEmailDomain = "";
        }
    }
}
