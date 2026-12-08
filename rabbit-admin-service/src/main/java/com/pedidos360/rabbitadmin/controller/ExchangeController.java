package com.pedidos360.rabbitadmin.controller;

import com.pedidos360.rabbitadmin.dto.ApiResponseDTO;
import com.pedidos360.rabbitadmin.dto.ExchangeCreateRequest;
import com.pedidos360.rabbitadmin.dto.RabbitViews.ExchangeView;
import com.pedidos360.rabbitadmin.service.RabbitAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Recurso "exchanges" (solo ADMIN):
 *   POST   /api/rabbit/exchanges          crea un exchange (direct | topic | fanout | headers)
 *   GET    /api/rabbit/exchanges          lista exchanges
 *   DELETE /api/rabbit/exchanges/{name}   elimina (?force=true para los de la topologia base)
 */
@RestController
@RequestMapping("/api/rabbit/exchanges")
@PreAuthorize("hasRole('ADMIN')")
public class ExchangeController {

    private final RabbitAdminService adminService;

    public ExchangeController(RabbitAdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping
    public ResponseEntity<ApiResponseDTO<ExchangeView>> create(@Valid @RequestBody ExchangeCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponseDTO<>(
                true, HttpStatus.CREATED.value(), "Exchange creado satisfactoriamente",
                adminService.createExchange(request), 1L));
    }

    @GetMapping
    public ResponseEntity<ApiResponseDTO<List<ExchangeView>>> list() {
        List<ExchangeView> exchanges = adminService.listExchanges();
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Exchanges obtenidos satisfactoriamente", exchanges, (long) exchanges.size()));
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<ApiResponseDTO<Object>> delete(@PathVariable String name,
                                                         @RequestParam(defaultValue = "false") boolean force) {
        adminService.deleteExchange(name, force);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Exchange eliminado satisfactoriamente", null, 1L));
    }
}
