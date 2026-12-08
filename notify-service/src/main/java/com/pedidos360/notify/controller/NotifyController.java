package com.pedidos360.notify.controller;

import com.pedidos360.notify.service.NotifyStats;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoints internos de notify-service (NO se publican en API Gateway: el servicio es solo un consumidor).
 * Sirven para la demo: contadores por cola y ultimos mensajes muertos.
 */
@RestController
@RequestMapping("/api/notify")
public class NotifyController {

    private final NotifyStats stats;

    public NotifyController(NotifyStats stats) {
        this.stats = stats;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("ok", true, "statusCode", 200, "service", "notify-service",
                "message", "notify-service funcionando correctamente");
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return stats.snapshot();
    }

    @GetMapping("/dead-letters")
    public List<Map<String, Object>> deadLetters() {
        return stats.recentDeadLetters();
    }
}
