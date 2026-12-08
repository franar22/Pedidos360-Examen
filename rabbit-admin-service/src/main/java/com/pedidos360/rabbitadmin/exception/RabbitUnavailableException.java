package com.pedidos360.rabbitadmin.exception;

/** Ningun nodo de RabbitMQ responde (caidos o timeout). Se traduce a HTTP 503. */
public class RabbitUnavailableException extends RuntimeException {
    public RabbitUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
