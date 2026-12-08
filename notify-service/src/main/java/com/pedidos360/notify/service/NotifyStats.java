package com.pedidos360.notify.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Contadores por cola y ultimos mensajes muertos (para la demo y las metricas de "tasa de DLQ por cola"). */
@Component
public class NotifyStats {

    private static final int MAX_DEAD_LETTERS = 50;

    private final Map<String, AtomicLong> processed = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> retried = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> deadLettered = new ConcurrentHashMap<>();
    private final Deque<Map<String, Object>> recentDeadLetters = new ArrayDeque<>();

    public void processed(String queue) {
        inc(processed, queue);
    }

    public void retried(String queue) {
        inc(retried, queue);
    }

    public void deadLettered(String queue) {
        inc(deadLettered, queue);
    }

    public synchronized void recordDeadLetter(String dlq, String originalQueue, String reason, String body) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("at", Instant.now().toString());
        entry.put("dlq", dlq);
        entry.put("originalQueue", originalQueue);
        entry.put("reason", reason);
        entry.put("body", body);
        recentDeadLetters.addFirst(entry);
        while (recentDeadLetters.size() > MAX_DEAD_LETTERS) {
            recentDeadLetters.removeLast();
        }
    }

    public synchronized List<Map<String, Object>> recentDeadLetters() {
        return new ArrayList<>(recentDeadLetters);
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("processed", toLongs(processed));
        out.put("retried", toLongs(retried));
        out.put("deadLettered", toLongs(deadLettered));
        return out;
    }

    private static void inc(Map<String, AtomicLong> map, String key) {
        map.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
    }

    private static Map<String, Long> toLongs(Map<String, AtomicLong> map) {
        Map<String, Long> out = new LinkedHashMap<>();
        map.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }
}
