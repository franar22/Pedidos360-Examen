package com.pedidos360.rabbitadmin.controller;

import com.pedidos360.rabbitadmin.dto.ApiResponseDTO;
import com.pedidos360.rabbitadmin.dto.PublishRequest;
import com.pedidos360.rabbitadmin.dto.RabbitViews.ClusterView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.PublishResult;
import com.pedidos360.rabbitadmin.dto.RabbitViews.TopologyResult;
import com.pedidos360.rabbitadmin.service.RabbitAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Clúster y topologia (solo ADMIN):
 *   GET  /api/rabbit/cluster                nodos del clúster (debe mostrar los 2) y version
 *   POST /api/rabbit/topology/bootstrap     recrea lo que falte de la topologia base (idempotente)
 *   POST /api/rabbit/publish                publica un mensaje de prueba (demostrar enrutamiento y DLQ)
 */
@RestController
@RequestMapping("/api/rabbit")
@PreAuthorize("hasRole('ADMIN')")
public class ClusterController {

    private final RabbitAdminService adminService;

    public ClusterController(RabbitAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/cluster")
    public ResponseEntity<ApiResponseDTO<ClusterView>> cluster() {
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Estado del clúster", adminService.cluster(), 1L));
    }

    @PostMapping("/topology/bootstrap")
    public ResponseEntity<ApiResponseDTO<TopologyResult>> bootstrap() {
        TopologyResult result = adminService.bootstrapTopology();
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Topologia base verificada", result,
                (long) (result.created().size() + result.alreadyExisted().size())));
    }

    @PostMapping("/publish")
    public ResponseEntity<ApiResponseDTO<PublishResult>> publish(@Valid @RequestBody PublishRequest request) {
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Mensaje publicado", adminService.publish(request), 1L));
    }
}
