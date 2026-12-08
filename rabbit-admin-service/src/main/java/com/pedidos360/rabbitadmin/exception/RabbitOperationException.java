package com.pedidos360.rabbitadmin.exception;

/** RabbitMQ rechazo la operacion por una razon no prevista (credenciales, error interno...). Se traduce a HTTP 502. */
public class RabbitOperationException extends RuntimeException {
    public RabbitOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
