package com.pedidos360.report.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Vistas de lectura de la reporteria. */
public final class ReportViews {

    private ReportViews() {
    }

    /** Ventas de una hora (hour = inicio de la hora, UTC). */
    public record HourlySales(LocalDateTime hour, long orders, BigDecimal sales) {}

    /** Lead time de un pedido entregado: minutos entre crearlo y entregarlo. */
    public record LeadTimePoint(Long orderId, double minutes) {}

    public record Kpis(String range,
                       LocalDateTime from,
                       long totalOrders,
                       long activeOrders,
                       BigDecimal totalSales,
                       Double averageLeadTimeMinutes,
                       Map<String, Long> ordersByStatus,
                       List<HourlySales> salesByHour,
                       List<LeadTimePoint> recentLeadTimes) {}

    public record TopProduct(Long productId, String productName, long units, BigDecimal revenue) {}
}
