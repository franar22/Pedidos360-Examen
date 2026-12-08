package com.pedidos360.report.service;

import com.pedidos360.report.dto.ReportViews.HourlySales;
import com.pedidos360.report.dto.ReportViews.Kpis;
import com.pedidos360.report.dto.ReportViews.LeadTimePoint;
import com.pedidos360.report.dto.ReportViews.TopProduct;
import com.pedidos360.report.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.report.model.ProcessedEvent;
import com.pedidos360.report.model.ReportOrder;
import com.pedidos360.report.model.ReportOrderItem;
import com.pedidos360.report.repository.ProcessedEventRepository;
import com.pedidos360.report.repository.ReportOrderItemRepository;
import com.pedidos360.report.repository.ReportOrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reporteria en cuasi tiempo real.
 *  - record(): aplica un evento de Kafka a la proyeccion (idempotente por eventId).
 *  - kpis() / topProducts(): agregaciones de SOLO LECTURA sobre la proyeccion.
 * Rango: last<N>h | last<N>d  (ej. last24h, last7d).
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);
    private static final Pattern RANGE = Pattern.compile("^last(\\d{1,3})([hd])$");
    private static final Set<String> ACTIVE = Set.of("CREADO", "ACEPTADO", "EN_PREPARACION", "DESPACHADO");

    private final ReportOrderRepository orders;
    private final ReportOrderItemRepository items;
    private final ProcessedEventRepository processed;
    private final Clock clock;

    public ReportService(ReportOrderRepository orders, ReportOrderItemRepository items,
                         ProcessedEventRepository processed, Clock clock) {
        this.orders = orders;
        this.items = items;
        this.processed = processed;
        this.clock = clock;
    }

    // ================================================================== escritura (consumidor Kafka)
    /** @return true si se aplico, false si era un duplicado. */
    @Transactional
    public boolean record(OrderEventMessage event, String topic, int partition, long offset) {
        if (processed.existsById(event.eventId())) {
            log.info("Reporte: eventId={} ya aplicado, se ignora el duplicado", event.eventId());
            return false;
        }
        LocalDateTime when = LocalDateTime.ofInstant(event.occurredAt(), ZoneOffset.UTC);

        ReportOrder order = orders.findById(event.orderId()).orElse(null);
        boolean isNew = order == null;
        if (isNew) {
            order = new ReportOrder();
            order.setOrderId(event.orderId());
            order.setCreatedAt(when);
        }
        order.setCustomerEmail(event.customerEmail());
        order.setStatus(event.status());
        if (event.total() != null) {
            order.setTotal(event.total());
        }
        order.setUpdatedAt(when);
        if ("ENTREGADO".equals(event.status())) {
            order.setDeliveredAt(when);
        }
        orders.save(order);

        if ((isNew || !items.existsByOrderId(event.orderId())) && event.items() != null) {
            for (OrderEventMessage.Item i : event.items()) {
                ReportOrderItem row = new ReportOrderItem();
                row.setOrderId(event.orderId());
                row.setProductId(i.productId());
                row.setProductName(i.productName());
                row.setQuantity(i.quantity());
                row.setUnitPrice(i.unitPrice());
                items.save(row);
            }
        }
        processed.save(new ProcessedEvent(event.eventId()));
        log.info("Reporte: pedido={} estado={} (topic={} partition={} offset={})",
                event.orderId(), event.status(), topic, partition, offset);
        return true;
    }

    // ================================================================== lectura
    @Transactional(readOnly = true)
    public Kpis kpis(String range) {
        LocalDateTime from = fromOf(range);
        List<ReportOrder> inRange = orders.findByCreatedAtGreaterThanEqual(from);
        List<ReportOrder> sold = inRange.stream().filter(o -> !"CANCELADO".equals(o.getStatus())).toList();

        BigDecimal totalSales = sold.stream().map(ReportOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        long active = inRange.stream().filter(o -> ACTIVE.contains(o.getStatus())).count();

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String s : List.of("CREADO", "ACEPTADO", "EN_PREPARACION", "DESPACHADO", "ENTREGADO", "CANCELADO")) {
            byStatus.put(s, inRange.stream().filter(o -> s.equals(o.getStatus())).count());
        }

        Map<LocalDateTime, List<ReportOrder>> perHour = sold.stream()
                .collect(Collectors.groupingBy(o -> o.getCreatedAt().truncatedTo(ChronoUnit.HOURS), TreeMap::new, Collectors.toList()));
        List<HourlySales> salesByHour = perHour.entrySet().stream()
                .map(e -> new HourlySales(e.getKey(), e.getValue().size(),
                        e.getValue().stream().map(ReportOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add)))
                .toList();

        List<LeadTimePoint> leadTimes = inRange.stream()
                .filter(o -> o.getDeliveredAt() != null)
                .sorted(Comparator.comparing(ReportOrder::getDeliveredAt).reversed())
                .map(o -> new LeadTimePoint(o.getOrderId(), minutes(o)))
                .toList();
        Double avg = leadTimes.isEmpty() ? null
                : round(leadTimes.stream().mapToDouble(LeadTimePoint::minutes).average().orElse(0));

        return new Kpis(range, from, inRange.size(), active, totalSales, avg, byStatus, salesByHour,
                leadTimes.stream().limit(10).toList());
    }

    @Transactional(readOnly = true)
    public List<TopProduct> topProducts(String range, int limit) {
        LocalDateTime from = fromOf(range);
        Set<Long> ids = orders.findByCreatedAtGreaterThanEqual(from).stream()
                .filter(o -> !"CANCELADO".equals(o.getStatus()))
                .map(ReportOrder::getOrderId)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, List<ReportOrderItem>> byProduct = items.findByOrderIdIn(ids).stream()
                .collect(Collectors.groupingBy(ReportOrderItem::getProductId));

        return byProduct.entrySet().stream()
                .map(e -> {
                    List<ReportOrderItem> rows = e.getValue();
                    long units = rows.stream().mapToLong(ReportOrderItem::getQuantity).sum();
                    BigDecimal revenue = rows.stream()
                            .map(r -> r.getUnitPrice() == null ? BigDecimal.ZERO
                                    : r.getUnitPrice().multiply(BigDecimal.valueOf(r.getQuantity())))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new TopProduct(e.getKey(), rows.get(0).getProductName(), units, revenue);
                })
                .sorted(Comparator.comparingLong(TopProduct::units).reversed()
                        .thenComparing(TopProduct::productId))
                .limit(Math.max(1, Math.min(limit, 50)))
                .toList();
    }

    // ================================================================== utilidades
    LocalDateTime fromOf(String range) {
        Matcher m = RANGE.matcher(range == null ? "" : range.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException("range invalido: usa last<N>h o last<N>d (ej. last24h, last7d)");
        }
        long n = Long.parseLong(m.group(1));
        Duration d = "h".equals(m.group(2)) ? Duration.ofHours(n) : Duration.ofDays(n);
        return LocalDateTime.now(clock).minus(d);
    }

    private static double minutes(ReportOrder o) {
        return round(Duration.between(o.getCreatedAt(), o.getDeliveredAt()).toSeconds() / 60.0);
    }

    private static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
