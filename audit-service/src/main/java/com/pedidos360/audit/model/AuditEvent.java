package com.pedidos360.audit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Linea de tiempo de auditoria: QUIEN (actor) hizo QUE (tipo + cambio de estado) CUANDO (occurredAt, UTC)
 * y DESDE DONDE (servicio origen + topico/particion/offset de Kafka).
 * event_id UNIQUE = idempotencia: Kafka entrega "al menos una vez", un evento puede llegar repetido.
 * La tabla es de solo escritura para el consumidor y de solo lectura para la API.
 */
@Entity
@Table(name = "audit_event", indexes = {
        @Index(name = "idx_audit_order", columnList = "order_id"),
        @Index(name = "idx_audit_occurred", columnList = "occurred_at")})
@Getter
@Setter
@NoArgsConstructor
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "previous_status", length = 20)
    private String previousStatus;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "actor_id", length = 100)
    private String actorId;

    @Column(name = "actor_email", length = 255)
    private String actorEmail;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(name = "source", nullable = false, length = 60)
    private String source = "order-service";

    @Column(name = "kafka_topic", length = 120)
    private String kafkaTopic;

    @Column(name = "kafka_partition")
    private Integer kafkaPartition;

    @Column(name = "kafka_offset")
    private Long kafkaOffset;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt = LocalDateTime.now();
}
