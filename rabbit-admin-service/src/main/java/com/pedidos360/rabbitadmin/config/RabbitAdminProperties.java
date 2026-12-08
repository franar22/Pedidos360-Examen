package com.pedidos360.rabbitadmin.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Conexion a la Management API de RabbitMQ (application.yml, prefijo pedidos360.rabbit). */
@ConfigurationProperties(prefix = "pedidos360.rabbit")
public record RabbitAdminProperties(List<String> managementUrls,
                                    String username,
                                    String password,
                                    String vhost,
                                    int connectTimeoutMs,
                                    int readTimeoutMs,
                                    List<String> protectedPrefixes) {

    public RabbitAdminProperties {
        if (managementUrls == null || managementUrls.isEmpty()) {
            managementUrls = List.of("http://localhost:15672");
        }
        if (vhost == null || vhost.isBlank()) {
            vhost = "/";
        }
        if (connectTimeoutMs <= 0) {
            connectTimeoutMs = 3000;
        }
        if (readTimeoutMs <= 0) {
            readTimeoutMs = 8000;
        }
        if (protectedPrefixes == null) {
            protectedPrefixes = List.of();
        }
    }

    public boolean isProtected(String name) {
        return protectedPrefixes.stream().anyMatch(name::startsWith);
    }
}
