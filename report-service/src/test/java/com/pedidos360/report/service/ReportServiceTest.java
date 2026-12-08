package com.pedidos360.report.service;

import com.pedidos360.report.dto.ReportViews.Kpis;
import com.pedidos360.report.dto.ReportViews.TopProduct;
import com.pedidos360.report.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.report.model.ReportOrder;
import com.pedidos360.report.model.ReportOrderItem;
import com.pedidos360.report.repository.ProcessedEventRepository;
import com.pedidos360.report.repository.ReportOrderItemRepository;
import com.pedidos360.report.repository.ReportOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

    private ReportOrderRepository orders;
    private ReportOrderItemRepository items;
    private ProcessedEventRepository processed;
    private ReportService service;

    @BeforeEach
    void setUp() {
        orders = mock(ReportOrderRepository.class);
        items = mock(ReportOrderItemRepository.class);
        processed = mock(ProcessedEventRepository.class);
        service = new ReportService(orders, items, processed, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private ReportOrder order(long id, String status, String total, String created, String delivered) {
        ReportOrder o = new ReportOrder();
        o.setOrderId(id);
        o.setStatus(status);
        o.setTotal(new BigDecimal(total));
        o.setCreatedAt(LocalDateTime.parse(created));
        o.setUpdatedAt(LocalDateTime.parse(created));
        if (delivered != null) {
            o.setDeliveredAt(LocalDateTime.parse(delivered));
        }
        return o;
    }

    @Test
    void kpisComputeSalesLeadTimeAndStatusCounts() {
        when(orders.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(
                order(1, "ENTREGADO", "1000", "2026-12-07T10:05:00", "2026-12-07T10:35:00"),   // lead time 30 min
                order(2, "ENTREGADO", "2000", "2026-12-07T10:40:00", "2026-12-07T11:30:00"),   // 50 min
                order(3, "ACEPTADO", "500", "2026-12-07T11:10:00", null),
                order(4, "CANCELADO", "9999", "2026-12-07T11:20:00", null)));

        Kpis kpis = service.kpis("last24h");

        assertEquals(4, kpis.totalOrders());
        assertEquals(1, kpis.activeOrders());                                   // solo el ACEPTADO
        assertEquals(new BigDecimal("3500"), kpis.totalSales());                // el cancelado no vende
        assertEquals(40.0, kpis.averageLeadTimeMinutes());
        assertEquals(2L, kpis.ordersByStatus().get("ENTREGADO"));
        assertEquals(2, kpis.salesByHour().size());                             // horas 10:00 y 11:00
        assertEquals(2L, kpis.salesByHour().get(0).orders());
        assertEquals(LocalDateTime.parse("2026-12-06T12:00:00"), kpis.from());
    }

    @Test
    void leadTimeIsNullWhenNothingWasDelivered() {
        when(orders.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(
                order(1, "CREADO", "100", "2026-12-07T10:00:00", null)));
        assertEquals(null, service.kpis("last24h").averageLeadTimeMinutes());
    }

    @Test
    void topProductsRankByUnitsAndIgnoreCancelledOrders() {
        when(orders.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(
                order(1, "ENTREGADO", "0", "2026-12-07T10:00:00", "2026-12-07T10:30:00"),
                order(2, "CANCELADO", "0", "2026-12-07T10:00:00", null)));
        when(items.findByOrderIdIn(any())).thenReturn(List.of(
                item(1, 10L, "Pan", 3, "500"),
                item(1, 20L, "Cafe", 5, "1000")));

        List<TopProduct> top = service.topProducts("last7d", 5);

        assertEquals(2, top.size());
        assertEquals("Cafe", top.get(0).productName());
        assertEquals(5L, top.get(0).units());
        assertEquals(0, new BigDecimal("5000").compareTo(top.get(0).revenue()));
    }

    private ReportOrderItem item(long orderId, long productId, String name, int qty, String price) {
        ReportOrderItem i = new ReportOrderItem();
        i.setOrderId(orderId);
        i.setProductId(productId);
        i.setProductName(name);
        i.setQuantity(qty);
        i.setUnitPrice(new BigDecimal(price));
        return i;
    }

    @Test
    void invalidRangeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.kpis("ayer"));
    }

    @Test
    void recordCreatesProjectionAndMarksEventProcessed() {
        when(processed.existsById("ev-1")).thenReturn(false);
        when(orders.findById(7L)).thenReturn(Optional.empty());
        var event = new OrderEventMessage("ev-1", "PedidoCreado", 2, NOW, 7L, "c1", "c@x.cl", null, "CREADO",
                new BigDecimal("1500"), List.of(new OrderEventMessage.Item(1L, "Pan", 3, new BigDecimal("500"))),
                "c1", "c@x.cl");

        assertTrue(service.record(event, "t", 0, 0L));

        verify(orders).save(any(ReportOrder.class));
        verify(items).save(any(ReportOrderItem.class));
        verify(processed).save(any());
    }

    @Test
    void duplicateEventIsIgnored() {
        when(processed.existsById("ev-1")).thenReturn(true);
        var event = new OrderEventMessage("ev-1", "PedidoCreado", 2, NOW, 7L, "c1", "c@x.cl", null, "CREADO",
                BigDecimal.TEN, List.of(), "c1", "c@x.cl");

        assertFalse(service.record(event, "t", 0, 0L));
        verify(orders, never()).save(any());
    }
}
