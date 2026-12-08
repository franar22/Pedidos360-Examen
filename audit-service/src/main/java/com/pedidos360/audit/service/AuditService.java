package com.pedidos360.audit.service;

import com.pedidos360.audit.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.audit.model.AuditEvent;
import com.pedidos360.audit.repository.AuditEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Logica de auditoria (sin Kafka en las firmas de negocio salvo los metadatos de origen):
 *  - record(): guarda un evento en la timeline. Idempotente por eventId.
 *  - search()/timeline(): consultas de SOLO LECTURA para la API.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    /** @return true si se guardo, false si era un duplicado. */
    @Transactional
    public boolean record(OrderEventMessage event, String topic, int partition, long offset) {
        if (repository.existsByEventId(event.eventId())) {
            log.info("Auditoria: eventId={} ya registrado, se ignora el duplicado", event.eventId());
            return false;
        }
        AuditEvent entry = new AuditEvent();
        entry.setEventId(event.eventId());
        entry.setOrderId(event.orderId());
        entry.setEventType(event.type());
        entry.setPreviousStatus(event.previousStatus());
        entry.setStatus(event.status());
        entry.setActorId(event.actorId());
        entry.setActorEmail(event.actorEmail() != null ? event.actorEmail() : event.customerEmail());
        entry.setCustomerEmail(event.customerEmail());
        entry.setKafkaTopic(topic);
        entry.setKafkaPartition(partition);
        entry.setKafkaOffset(offset);
        entry.setOccurredAt(LocalDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC));
        try {
            repository.saveAndFlush(entry);
            log.info("Auditoria: pedido={} {} -> {} por {}", event.orderId(), event.previousStatus(),
                    event.status(), entry.getActorEmail());
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            log.info("Auditoria: eventId={} duplicado concurrente, se ignora", event.eventId());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> search(Long orderId, String actor, String type, String status,
                                   LocalDateTime from, LocalDateTime to, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        PageRequest pageable = PageRequest.of(Math.max(0, page), safeSize,
                Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return repository.search(orderId, blankToNull(actor), blankToNull(type), blankToNull(status), from, to, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> timeline(Long orderId) {
        return repository.findByOrderIdOrderByOccurredAtAscIdAsc(orderId);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
