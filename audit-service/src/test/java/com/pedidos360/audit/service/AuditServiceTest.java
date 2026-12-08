package com.pedidos360.audit.service;

import com.pedidos360.audit.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.audit.model.AuditEvent;
import com.pedidos360.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditServiceTest {

    private final AuditEventRepository repository = mock(AuditEventRepository.class);
    private final AuditService service = new AuditService(repository);

    private OrderEventMessage event(String actorEmail) {
        return new OrderEventMessage("ev-1", "PedidoEstadoCambiado", 2, Instant.parse("2026-12-01T10:00:00Z"), 5L,
                "c1", "cliente@mail.com", "CREADO", "ACEPTADO", BigDecimal.TEN,
                List.of(new OrderEventMessage.Item(1L, "Pan", 2, BigDecimal.ONE)), "op1", actorEmail);
    }

    @Test
    void storesWhoWhatWhenAndWhere() {
        when(repository.existsByEventId("ev-1")).thenReturn(false);

        assertTrue(service.record(event("operador@mail.com"), "pedidos360.pedidos.eventos", 2, 41L));

        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).saveAndFlush(captor.capture());
        AuditEvent saved = captor.getValue();
        assertEquals("operador@mail.com", saved.getActorEmail());
        assertEquals("ACEPTADO", saved.getStatus());
        assertEquals(2, saved.getKafkaPartition());
        assertEquals(41L, saved.getKafkaOffset());
        assertEquals(10, saved.getOccurredAt().getHour());
    }

    @Test
    void duplicateEventIsIgnored() {
        when(repository.existsByEventId("ev-1")).thenReturn(true);
        assertFalse(service.record(event("operador@mail.com"), "t", 0, 0L));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void actorFallsBackToCustomerWhenMissing() {
        service.record(event(null), "t", 0, 0L);
        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).saveAndFlush(captor.capture());
        assertEquals("cliente@mail.com", captor.getValue().getActorEmail());
    }
}
