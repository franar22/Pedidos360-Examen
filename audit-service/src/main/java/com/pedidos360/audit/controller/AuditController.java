package com.pedidos360.audit.controller;

import com.pedidos360.audit.dto.ApiResponseDTO;
import com.pedidos360.audit.model.AuditEvent;
import com.pedidos360.audit.service.AuditService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * API de auditoria: SOLO LECTURA (no hay POST/PUT/DELETE: la unica forma de escribir es consumir Kafka).
 * Roles: ADMIN y AUDITOR.
 *   GET /api/audit/events?orderId=&actor=&type=&status=&from=&to=&page=&size=
 *   GET /api/audit/orders/{orderId}/timeline
 * Fechas en ISO-8601 UTC, ej. 2026-12-01T00:00:00
 */
@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasAnyRole('ADMIN', 'AUDITOR')")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/events")
    public ResponseEntity<ApiResponseDTO<List<AuditEvent>>> events(
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Page<AuditEvent> result = auditService.search(orderId, actor, type, status, from, to, page, size);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Eventos de auditoria", result.getContent(), result.getTotalElements()));
    }

    @GetMapping("/orders/{orderId}/timeline")
    public ResponseEntity<ApiResponseDTO<List<AuditEvent>>> timeline(@PathVariable Long orderId) {
        List<AuditEvent> timeline = auditService.timeline(orderId);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Timeline del pedido", timeline, (long) timeline.size()));
    }
}
