package com.pedidos360.rabbitadmin.dto;

import java.util.List;

/** Vistas de lectura (lo que devuelve la API de este servicio). */
public final class RabbitViews {

    private RabbitViews() {
    }

    public record NodeView(String name, boolean running, long memUsedBytes, long memLimitBytes,
                           long fdUsed, long uptimeMs) {}

    public record ClusterView(String clusterName, String rabbitVersion, int nodeCount, List<NodeView> nodes) {}

    public record QueueView(String name, String state, String type, boolean durable,
                            long messages, long ready, long unacknowledged, int consumers,
                            String node, String deadLetterExchange, String deadLetterRoutingKey,
                            boolean protectedQueue) {}

    public record ExchangeView(String name, String type, boolean durable, boolean internal, boolean protectedExchange) {}

    public record BindingView(String source, String destination, String destinationType, String routingKey) {}

    public record PublishResult(boolean routed, String exchange, String routingKey) {}

    public record TopologyResult(List<String> created, List<String> alreadyExisted) {}
}
