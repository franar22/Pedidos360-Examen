package com.pedidos360.report.controller;

import com.pedidos360.report.dto.ApiResponseDTO;
import com.pedidos360.report.dto.ReportViews.Kpis;
import com.pedidos360.report.dto.ReportViews.TopProduct;
import com.pedidos360.report.service.ReportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API de reporteria: SOLO LECTURA, solo ADMIN. Los datos vienen de Kafka (no bloquean el core de pedidos).
 *   GET /api/report/kpis?range=last24h           ventas por hora, lead time, pedidos activos y por estado
 *   GET /api/report/top-products?range=last7d    productos mas vendidos
 */
@RestController
@RequestMapping("/api/report")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/kpis")
    public ResponseEntity<ApiResponseDTO<Kpis>> kpis(@RequestParam(defaultValue = "last24h") String range) {
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "KPIs calculados desde los eventos de Kafka", reportService.kpis(range), 1L));
    }

    @GetMapping("/top-products")
    public ResponseEntity<ApiResponseDTO<List<TopProduct>>> topProducts(
            @RequestParam(defaultValue = "last7d") String range,
            @RequestParam(defaultValue = "5") int limit) {
        List<TopProduct> top = reportService.topProducts(range, limit);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Productos mas vendidos", top, (long) top.size()));
    }
}
