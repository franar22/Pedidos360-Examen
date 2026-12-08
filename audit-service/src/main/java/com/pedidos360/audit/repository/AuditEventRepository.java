package com.pedidos360.audit.repository;

import com.pedidos360.audit.model.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    boolean existsByEventId(String eventId);

    List<AuditEvent> findByOrderIdOrderByOccurredAtAscIdAsc(Long orderId);

    /** Busqueda con filtros opcionales (null = sin filtro): pedido, actor (contiene), tipo de evento y rango de fechas. */
    @Query("select a from AuditEvent a where "
            + "(:orderId is null or a.orderId = :orderId) "
            + "and (:actor is null or lower(a.actorEmail) like lower(concat('%', :actor, '%'))) "
            + "and (:type is null or a.eventType = :type) "
            + "and (:status is null or a.status = :status) "
            + "and (:from is null or a.occurredAt >= :from) "
            + "and (:to is null or a.occurredAt <= :to)")
    Page<AuditEvent> search(@Param("orderId") Long orderId,
                            @Param("actor") String actor,
                            @Param("type") String type,
                            @Param("status") String status,
                            @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to,
                            Pageable pageable);
}
