package com.pedidos360.rabbitadmin.controller;

import com.pedidos360.rabbitadmin.dto.ApiResponseDTO;
import com.pedidos360.rabbitadmin.dto.QueueCreateRequest;
import com.pedidos360.rabbitadmin.dto.RabbitViews.QueueView;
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
import java.util.Map;

/**
 * Recurso "queues" (solo ADMIN):
 *   POST   /api/rabbit/queues                   crea una cola (con DLQ opcional)
 *   GET    /api/rabbit/queues                   lista colas (mensajes, consumidores, DLX)
 *   GET    /api/rabbit/queues/{name}            detalle
 *   GET    /api/rabbit/queues/{name}/messages   mira mensajes sin consumirlos (ej. contenido de una DLQ)
 *   DELETE /api/rabbit/queues/{name}/contents   vacia la cola
 *   DELETE /api/rabbit/queues/{name}            elimina la cola (?force=true para las de la topologia base)
 */
@RestController
@RequestMapping("/api/rabbit/queues")
@PreAuthorize("hasRole('ADMIN')")
public class QueueController {

    private final RabbitAdminService adminService;

    public QueueController(RabbitAdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping
    public ResponseEntity<ApiResponseDTO<QueueView>> create(@Valid @RequestBody QueueCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponseDTO<>(
                true, HttpStatus.CREATED.value(), "Cola creada satisfactoriamente",
                adminService.createQueue(request), 1L));
    }

    @GetMapping
    public ResponseEntity<ApiResponseDTO<List<QueueView>>> list() {
        List<QueueView> queues = adminService.listQueues();
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Colas obtenidas satisfactoriamente", queues, (long) queues.size()));
    }

    @GetMapping("/{name}")
    public ResponseEntity<ApiResponseDTO<QueueView>> get(@PathVariable String name) {
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Cola encontrada", adminService.getQueue(name), 1L));
    }

    @GetMapping("/{name}/messages")
    public ResponseEntity<ApiResponseDTO<List<Map<String, Object>>>> messages(
            @PathVariable String name, @RequestParam(defaultValue = "5") int count) {
        List<Map<String, Object>> messages = adminService.peekMessages(name, count);
        long size = messages == null ? 0 : messages.size();
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Mensajes de la cola (no se consumen)", messages, size));
    }

    @DeleteMapping("/{name}/contents")
    public ResponseEntity<ApiResponseDTO<Object>> purge(@PathVariable String name) {
        adminService.purgeQueue(name);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Cola vaciada satisfactoriamente", null, 1L));
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<ApiResponseDTO<Object>> delete(@PathVariable String name,
                                                         @RequestParam(defaultValue = "false") boolean force) {
        adminService.deleteQueue(name, force);
        return ResponseEntity.ok(new ApiResponseDTO<>(
                true, HttpStatus.OK.value(), "Cola eliminada satisfactoriamente", null, 1L));
    }
}
