package com.pedidos360.notify.service;

/**
 * Comando invalido o corrupto: reintentar no sirve (siempre fallara). El listener lo rechaza (NACK sin requeue)
 * y RabbitMQ lo desvia a la DLQ de la cola.
 */
public class NonRecoverableCommandException extends RuntimeException {

    public NonRecoverableCommandException(String message) {
        super(message);
    }

    public NonRecoverableCommandException(String message, Throwable cause) {
        super(message, cause);
    }
}
