package com.pedidos360.report.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Proyeccion (vista de lectura) de un pedido, construida SOLO a partir de eventos Kafka (CQRS):
 * report-service no llama a order-service ni lee su base de datos. Los KPIs se calculan sobre esta tabla,
 * asi la reporteria nunca bloquea el core de pedidos.
 */
@Entity
@Table(name = "report_order", indexes = @Index(name = "idx_report_order_created", columnList = "created_at"))
@Getter
@Setter
@NoArgsConstructor
public class ReportOrder {

    /** Mismo id que el pedido en order-service (no es autogenerado). */
    @Id
    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Momento en que el pedido paso a ENTREGADO (null mientras no se entregue). Sirve para el lead time. */
    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;
}
