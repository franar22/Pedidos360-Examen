package com.pedidos360.rabbitadmin.service;

import com.pedidos360.rabbitadmin.config.RabbitAdminProperties;
import com.pedidos360.rabbitadmin.dto.BindingRequest;
import com.pedidos360.rabbitadmin.dto.ExchangeCreateRequest;
import com.pedidos360.rabbitadmin.dto.PublishRequest;
import com.pedidos360.rabbitadmin.dto.QueueCreateRequest;
import com.pedidos360.rabbitadmin.dto.RabbitViews.BindingView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.ClusterView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.ExchangeView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.NodeView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.PublishResult;
import com.pedidos360.rabbitadmin.dto.RabbitViews.QueueView;
import com.pedidos360.rabbitadmin.dto.RabbitViews.TopologyResult;
import com.pedidos360.rabbitadmin.exception.ConflictException;
import com.pedidos360.rabbitadmin.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.pedidos360.rabbitadmin.service.RabbitManagementClient.enc;

/**
 * Administracion del clúster RabbitMQ (Management API):
 *   colas       crear (con DLQ opcional) / listar / detalle / ver mensajes / vaciar / eliminar
 *   exchanges   crear (direct, topic, fanout, headers) / listar / eliminar
 *   bindings    crear / listar / eliminar
 *   topologia   recrear la topologia base del caso (6 colas, 3 exchanges, 9 bindings) de forma idempotente
 *   cluster     nodos y version
 * Los elementos de la topologia base (q.cmd.*, cmd.*) estan protegidos: borrarlos exige ?force=true.
 */
@Service
public class RabbitAdminService {

    private static final Logger log = LoggerFactory.getLogger(RabbitAdminService.class);

    // ------------------------------------------------------------------ topologia base del caso Pedidos360
    private static final String DLX = "cmd.dead.dlx";

    static final List<ExchangeCreateRequest> BASE_EXCHANGES = List.of(
            new ExchangeCreateRequest("cmd.direct", "direct", true),
            new ExchangeCreateRequest("cmd.topic", "topic", true),
            new ExchangeCreateRequest(DLX, "direct", true));

    /** Primero las DLQ (sin DLX propio), despues las colas de trabajo que apuntan a ellas. */
    static final List<QueueCreateRequest> BASE_QUEUES = List.of(
            new QueueCreateRequest("q.cmd.email.dlq", true, "classic", null, null, null, null),
            new QueueCreateRequest("q.cmd.kitchen.dlq", true, "classic", null, null, null, null),
            new QueueCreateRequest("q.cmd.invoice.dlq", true, "classic", null, null, null, null),
            new QueueCreateRequest("q.cmd.email", true, "classic", DLX, "email.send", null, null),
            new QueueCreateRequest("q.cmd.kitchen", true, "classic", DLX, "kitchen.ticket", null, null),
            new QueueCreateRequest("q.cmd.invoice", true, "classic", DLX, "invoice.gen", null, null));

    static final List<BindingRequest> BASE_BINDINGS = List.of(
            new BindingRequest("cmd.direct", "q.cmd.email", "email.send"),
            new BindingRequest("cmd.direct", "q.cmd.kitchen", "kitchen.ticket"),
            new BindingRequest("cmd.direct", "q.cmd.invoice", "invoice.gen"),
            new BindingRequest("cmd.topic", "q.cmd.email", "email.*"),
            new BindingRequest("cmd.topic", "q.cmd.kitchen", "kitchen.#"),
            new BindingRequest("cmd.topic", "q.cmd.invoice", "invoice.*"),
            new BindingRequest(DLX, "q.cmd.email.dlq", "email.send"),
            new BindingRequest(DLX, "q.cmd.kitchen.dlq", "kitchen.ticket"),
            new BindingRequest(DLX, "q.cmd.invoice.dlq", "invoice.gen"));

    private final RabbitManagementClient client;
    private final RabbitAdminProperties props;

    public RabbitAdminService(RabbitManagementClient client, RabbitAdminProperties props) {
        this.client = client;
        this.props = props;
    }

    private String vhost() {
        return enc(props.vhost());
    }

    // ================================================================== cluster
    public ClusterView cluster() {
        Map<String, Object> overview = client.getMap("/api/overview");
        List<NodeView> nodes = client.getList("/api/nodes").stream()
                .map(n -> new NodeView(
                        str(n.get("name")),
                        Boolean.TRUE.equals(n.get("running")),
                        num(n.get("mem_used")), num(n.get("mem_limit")),
                        num(n.get("fd_used")), num(n.get("uptime"))))
                .toList();
        return new ClusterView(str(overview.get("cluster_name")), str(overview.get("rabbitmq_version")),
                nodes.size(), nodes);
    }

    // ================================================================== colas
    public List<QueueView> listQueues() {
        return client.getList("/api/queues/" + vhost()).stream().map(this::toQueueView).toList();
    }

    public QueueView getQueue(String name) {
        return toQueueView(client.getMap("/api/queues/" + vhost() + "/" + enc(name)));
    }

    public QueueView createQueue(QueueCreateRequest req) {
        if (queueExists(req.name())) {
            throw new ConflictException("La cola " + req.name() + " ya existe");
        }
        putQueue(req);
        log.info("Cola creada: {}", req.name());
        return getQueue(req.name());
    }

    public void deleteQueue(String name, boolean force) {
        if (props.isProtected(name) && !force) {
            throw new ConflictException("La cola " + name
                    + " pertenece a la topologia base del sistema. Si realmente quieres borrarla usa ?force=true");
        }
        client.delete("/api/queues/" + vhost() + "/" + enc(name));
        log.warn("Cola eliminada: {} (force={})", name, force);
    }

    public void purgeQueue(String name) {
        client.delete("/api/queues/" + vhost() + "/" + enc(name) + "/contents");
        log.warn("Cola vaciada: {}", name);
    }

    /** Mira los primeros mensajes SIN consumirlos (ack_requeue_true): sirve para inspeccionar una DLQ. */
    public List<Map<String, Object>> peekMessages(String name, int count) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("count", Math.max(1, Math.min(count, 50)));
        body.put("ackmode", "ack_requeue_true");
        body.put("encoding", "auto");
        body.put("truncate", 20000);
        return client.postForList("/api/queues/" + vhost() + "/" + enc(name) + "/get", body);
    }

    // ================================================================== exchanges
    public List<ExchangeView> listExchanges() {
        return client.getList("/api/exchanges/" + vhost()).stream()
                .filter(e -> !str(e.get("name")).isEmpty())            // el exchange por defecto ("") no se administra
                .map(this::toExchangeView)
                .toList();
    }

    public ExchangeView createExchange(ExchangeCreateRequest req) {
        if (exchangeExists(req.name())) {
            throw new ConflictException("El exchange " + req.name() + " ya existe");
        }
        putExchange(req);
        log.info("Exchange creado: {} ({})", req.name(), req.type());
        return toExchangeView(client.getMap("/api/exchanges/" + vhost() + "/" + enc(req.name())));
    }

    public void deleteExchange(String name, boolean force) {
        if (name.startsWith("amq.")) {
            throw new ConflictException("Los exchanges amq.* son del sistema y no se pueden eliminar");
        }
        if (props.isProtected(name) && !force) {
            throw new ConflictException("El exchange " + name
                    + " pertenece a la topologia base del sistema. Si realmente quieres borrarlo usa ?force=true");
        }
        client.delete("/api/exchanges/" + vhost() + "/" + enc(name));
        log.warn("Exchange eliminado: {} (force={})", name, force);
    }

    // ================================================================== bindings
    public List<BindingView> listBindings() {
        return client.getList("/api/bindings/" + vhost()).stream()
                .filter(b -> !str(b.get("source")).isEmpty())          // enlaces implicitos del exchange por defecto
                .map(this::toBindingView)
                .toList();
    }

    public BindingView createBinding(BindingRequest req) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("routing_key", req.routingKey());
        body.put("arguments", Map.of());
        client.post("/api/bindings/" + vhost() + "/e/" + enc(req.exchange()) + "/q/" + enc(req.queue()), body);
        log.info("Binding creado: {} -> {} [{}]", req.exchange(), req.queue(), req.routingKey());
        return new BindingView(req.exchange(), req.queue(), "queue", req.routingKey());
    }

    public void deleteBinding(String exchange, String queue, String routingKey) {
        String base = "/api/bindings/" + vhost() + "/e/" + enc(exchange) + "/q/" + enc(queue);
        // La API identifica el enlace por "properties_key": se busca el del routing key indicado y se usa tal cual.
        String propertiesKey = client.getList(base).stream()
                .filter(b -> routingKey.equals(str(b.get("routing_key"))))
                .map(b -> str(b.get("properties_key")))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No existe un binding " + exchange + " -> " + queue
                        + " con routing key '" + routingKey + "'"));
        client.delete(base + "/" + propertiesKey);
        log.warn("Binding eliminado: {} -> {} [{}]", exchange, queue, routingKey);
    }

    // ================================================================== topologia base
    /** Crea lo que falte de la topologia del caso (idempotente): sirve para recuperarla si alguien la borro. */
    public TopologyResult bootstrapTopology() {
        List<String> created = new ArrayList<>();
        List<String> existed = new ArrayList<>();

        Set<String> exchanges = listExchanges().stream().map(ExchangeView::name).collect(Collectors.toSet());
        for (ExchangeCreateRequest ex : BASE_EXCHANGES) {
            if (exchanges.contains(ex.name())) {
                existed.add("exchange " + ex.name());
            } else {
                putExchange(ex);
                created.add("exchange " + ex.name());
            }
        }

        Set<String> queues = listQueues().stream().map(QueueView::name).collect(Collectors.toSet());
        for (QueueCreateRequest q : BASE_QUEUES) {
            if (queues.contains(q.name())) {
                existed.add("cola " + q.name());
            } else {
                putQueue(q);
                created.add("cola " + q.name());
            }
        }

        Set<String> bindings = listBindings().stream()
                .map(b -> b.source() + "|" + b.destination() + "|" + b.routingKey())
                .collect(Collectors.toSet());
        for (BindingRequest b : BASE_BINDINGS) {
            String label = "binding " + b.exchange() + " -> " + b.queue() + " [" + b.routingKey() + "]";
            if (bindings.contains(b.exchange() + "|" + b.queue() + "|" + b.routingKey())) {
                existed.add(label);
            } else {
                createBinding(b);
                created.add(label);
            }
        }
        log.info("Topologia base verificada: {} elementos creados, {} ya existian", created.size(), existed.size());
        return new TopologyResult(created, existed);
    }

    // ================================================================== publicar mensaje de prueba
    public PublishResult publish(PublishRequest req) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("properties", Map.of("content_type", "application/json"));
        body.put("routing_key", req.routingKey());
        body.put("payload", req.payload());
        body.put("payload_encoding", "string");
        Map<String, Object> result = client.post(
                "/api/exchanges/" + vhost() + "/" + enc(req.exchange()) + "/publish", body);
        boolean routed = result != null && Boolean.TRUE.equals(result.get("routed"));
        return new PublishResult(routed, req.exchange(), req.routingKey());
    }

    // ================================================================== privados
    private boolean queueExists(String name) {
        try {
            client.getMap("/api/queues/" + vhost() + "/" + enc(name));
            return true;
        } catch (NotFoundException notFound) {
            return false;
        }
    }

    private boolean exchangeExists(String name) {
        try {
            client.getMap("/api/exchanges/" + vhost() + "/" + enc(name));
            return true;
        } catch (NotFoundException notFound) {
            return false;
        }
    }

    private void putQueue(QueueCreateRequest req) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("x-queue-type", req.queueType() == null || req.queueType().isBlank() ? "classic" : req.queueType());
        if (req.deadLetterExchange() != null && !req.deadLetterExchange().isBlank()) {
            args.put("x-dead-letter-exchange", req.deadLetterExchange());
            if (req.deadLetterRoutingKey() != null && !req.deadLetterRoutingKey().isBlank()) {
                args.put("x-dead-letter-routing-key", req.deadLetterRoutingKey());
            }
        }
        if (req.messageTtlMs() != null && req.messageTtlMs() > 0) {
            args.put("x-message-ttl", req.messageTtlMs());
        }
        if (req.maxLength() != null && req.maxLength() > 0) {
            args.put("x-max-length", req.maxLength());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("durable", req.durable() == null || req.durable());
        body.put("auto_delete", false);
        body.put("arguments", args);
        client.put("/api/queues/" + vhost() + "/" + enc(req.name()), body);
    }

    private void putExchange(ExchangeCreateRequest req) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", req.type());
        body.put("durable", req.durable() == null || req.durable());
        body.put("auto_delete", false);
        body.put("internal", false);
        body.put("arguments", Map.of());
        client.put("/api/exchanges/" + vhost() + "/" + enc(req.name()), body);
    }

    private QueueView toQueueView(Map<String, Object> q) {
        Map<?, ?> args = q.get("arguments") instanceof Map<?, ?> m ? m : Map.of();
        String name = str(q.get("name"));
        return new QueueView(name, str(q.get("state")), str(q.get("type")),
                Boolean.TRUE.equals(q.get("durable")),
                num(q.get("messages")), num(q.get("messages_ready")), num(q.get("messages_unacknowledged")),
                (int) num(q.get("consumers")), str(q.get("node")),
                args.get("x-dead-letter-exchange") == null ? null : String.valueOf(args.get("x-dead-letter-exchange")),
                args.get("x-dead-letter-routing-key") == null ? null : String.valueOf(args.get("x-dead-letter-routing-key")),
                props.isProtected(name));
    }

    private ExchangeView toExchangeView(Map<String, Object> e) {
        String name = str(e.get("name"));
        return new ExchangeView(name, str(e.get("type")), Boolean.TRUE.equals(e.get("durable")),
                Boolean.TRUE.equals(e.get("internal")), props.isProtected(name));
    }

    private BindingView toBindingView(Map<String, Object> b) {
        return new BindingView(str(b.get("source")), str(b.get("destination")),
                str(b.get("destination_type")), str(b.get("routing_key")));
    }

    static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }
}
