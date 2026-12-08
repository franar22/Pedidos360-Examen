package com.pedidos360.rabbitadmin.controller;

import com.pedidos360.rabbitadmin.dto.ApiResponseDTO;
import com.pedidos360.rabbitadmin.dto.BindingRequest;
import com.pedidos360.rabbitadmin.dto.RabbitViews.BindingView;
import com.pedidos360.rabbitadmin.service.RabbitAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Recurso "bindings" (solo ADMIN):
 *   POST   /api/rabbit/bindings                                         enlaza exchange -> cola con routing key / patron
 *   GET    /api/rabbit/bindings                                         lista enlaces
 *   DELETE /api/rabbit/bindings?exchange=..&queue=..&routingKey=..      elimina un enlace
 */
@RestController
@RequestMapping("/api/rabbit/bindings")
@PreAuthorize("hasRole('ADMIN')")
public class BindingController {

    private final RabbitAdminService adminService;

    public BindingController(RabbitAdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping
    public ResponseEntity<ApiResponseDTO<BindingView>> create(@Valid @RequestBody BindingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponseDTO<>(
                true, HttpStatus.CREATED.value(), "Binding creado satisfactoriamente",
                adminService.createBinding(request), 1L));
    }

    @GetMapping
    public ResponseEntity<ApiResponseDTO<List<BindingView>>> list() {
        List<BindingView> bindings = adminService.listBindings();
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Bindings obtenidos satisfactoriamente", bindings, (long) bindings.size()));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponseDTO<Object>> delete(@RequestParam String exchange,
                                                         @RequestParam String queue,
                                                         @RequestParam String routingKey) {
        adminService.deleteBinding(exchange, queue, routingKey);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Binding eliminado satisfactoriamente", null, 1L));
    }
}
