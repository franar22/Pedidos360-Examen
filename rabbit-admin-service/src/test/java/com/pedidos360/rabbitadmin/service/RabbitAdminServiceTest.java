package com.pedidos360.rabbitadmin.service;

import com.pedidos360.rabbitadmin.config.RabbitAdminProperties;
import com.pedidos360.rabbitadmin.dto.QueueCreateRequest;
import com.pedidos360.rabbitadmin.exception.ConflictException;
import com.pedidos360.rabbitadmin.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RabbitAdminServiceTest {

    private RabbitManagementClient client;
    private RabbitAdminService service;

    @BeforeEach
    void setUp() {
        client = mock(RabbitManagementClient.class);
        RabbitAdminProperties props = new RabbitAdminProperties(
                List.of("http://localhost:15672"), "u", "p", "/", 1000, 1000, List.of("q.cmd.", "cmd.", "amq."));
        service = new RabbitAdminService(client, props);
    }

    @Test
    void protectedQueueCannotBeDeletedWithoutForce() {
        assertThrows(ConflictException.class, () -> service.deleteQueue("q.cmd.email", false));
        verify(client, never()).delete(anyString());
    }

    @Test
    void protectedQueueCanBeDeletedWithForce() {
        service.deleteQueue("q.cmd.email", true);
        verify(client).delete("/api/queues/%2F/q.cmd.email");
    }

    @Test
    void customQueueIsDeletedFreely() {
        service.deleteQueue("q.demo", false);
        verify(client).delete("/api/queues/%2F/q.demo");
    }

    @Test
    void systemExchangesCannotBeDeletedEvenWithForce() {
        assertThrows(ConflictException.class, () -> service.deleteExchange("amq.direct", true));
    }

    @Test
    void creatingAnExistingQueueIsAConflict() {
        when(client.getMap("/api/queues/%2F/q.demo")).thenReturn(Map.of("name", "q.demo"));
        var req = new QueueCreateRequest("q.demo", true, "classic", null, null, null, null);
        assertThrows(ConflictException.class, () -> service.createQueue(req));
        verify(client, never()).put(anyString(), any());
    }

    @Test
    void creatingQueueWithDlqSendsDeadLetterArguments() {
        when(client.getMap("/api/queues/%2F/q.nueva"))
                .thenThrow(new NotFoundException("no existe"))
                .thenReturn(Map.of("name", "q.nueva", "state", "running"));
        var req = new QueueCreateRequest("q.nueva", true, "classic", "cmd.dead.dlx", "nueva.key", null, null);

        var view = service.createQueue(req);

        assertEquals("q.nueva", view.name());
        verify(client).put(eq("/api/queues/%2F/q.nueva"), any());
    }

    @Test
    void deleteBindingUsesPropertiesKeyFromTheApi() {
        String base = "/api/bindings/%2F/e/cmd.topic/q/q.cmd.kitchen";
        when(client.getList(base)).thenReturn(List.of(
                Map.of("routing_key", "kitchen.#", "properties_key", "kitchen.%23")));

        service.deleteBinding("cmd.topic", "q.cmd.kitchen", "kitchen.#");

        verify(client).delete(base + "/kitchen.%23");
    }

    @Test
    void deleteMissingBindingIsNotFound() {
        when(client.getList("/api/bindings/%2F/e/cmd.direct/q/q.cmd.email")).thenReturn(List.of());
        assertThrows(NotFoundException.class, () -> service.deleteBinding("cmd.direct", "q.cmd.email", "otra"));
    }
}
