package com.pedidos360.notify.service;

import com.pedidos360.notify.config.NotifyProperties;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Recuerda los eventId ya procesados (cache acotada, en memoria) para que un comando entregado dos veces
 * (RabbitMQ garantiza "al menos una vez") NO repita el efecto: ni dos correos ni dos tickets.
 * En produccion con varias instancias se usaria Redis o una tabla; para el MVP sin base de datos basta la memoria.
 */
@Component
public class IdempotencyStore {

    private final Map<String, Boolean> seen;

    public IdempotencyStore(NotifyProperties properties) {
        final int max = properties.idempotencyCacheSize();
        this.seen = Collections.synchronizedMap(new LinkedHashMap<String, Boolean>(16, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > max;
            }
        });
    }

    /** true si es la primera vez que se ve este id (y lo registra); false si ya se habia procesado. */
    public boolean firstTime(String eventId) {
        return seen.putIfAbsent(eventId, Boolean.TRUE) == null;
    }

    /** Si el procesamiento fallo, se olvida el id para que el reintento si se ejecute. */
    public void forget(String eventId) {
        seen.remove(eventId);
    }
}
