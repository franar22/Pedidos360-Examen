package com.pedidos360.notify.service;

import com.pedidos360.notify.config.NotifyProperties;
import com.pedidos360.notify.messaging.dto.CommandEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Logica de negocio de los comandos (sin nada de AMQP: el ACK/NACK lo decide el listener).
 *  - valida el envelope y el tipo esperado por la cola  -> NonRecoverableCommandException si es invalido
 *  - idempotencia por eventId                            -> un duplicado se ignora
 *  - ejecuta el comando (email / ticket de cocina / boleta). El "envio" es simulado con log: para correo real se
 *    reemplaza el metodo sendEmail por Amazon SES sin tocar el resto.
 * Una RuntimeException distinta de NonRecoverable = fallo transitorio: el listener reintenta una vez y luego va a la DLQ.
 */
@Service
public class CommandProcessor {

    private static final Logger log = LoggerFactory.getLogger(CommandProcessor.class);

    public enum Result { PROCESSED, DUPLICATE }

    private final IdempotencyStore idempotency;
    private final NotifyProperties properties;

    public CommandProcessor(IdempotencyStore idempotency, NotifyProperties properties) {
        this.idempotency = idempotency;
        this.properties = properties;
    }

    public Result process(String expectedType, CommandEnvelope cmd) {
        validate(expectedType, cmd);

        if (!idempotency.firstTime(cmd.eventId())) {
            log.info("Comando duplicado eventId={} type={} pedido={}: se ignora (idempotencia)",
                    cmd.eventId(), cmd.type(), cmd.correlationId());
            return Result.DUPLICATE;
        }
        try {
            switch (cmd.type()) {
                case CommandEnvelope.EMAIL_SEND -> sendEmail(cmd);
                case CommandEnvelope.KITCHEN_TICKET -> printKitchenTicket(cmd);
                case CommandEnvelope.INVOICE_GEN -> generateInvoice(cmd);
                default -> throw new NonRecoverableCommandException("Tipo de comando desconocido: " + cmd.type());
            }
            return Result.PROCESSED;
        } catch (RuntimeException ex) {
            idempotency.forget(cmd.eventId());   // el reintento debe poder ejecutarse
            throw ex;
        }
    }

    // ------------------------------------------------------------------ validacion
    void validate(String expectedType, CommandEnvelope cmd) {
        if (cmd == null) {
            throw new NonRecoverableCommandException("Comando nulo");
        }
        if (isBlank(cmd.eventId()) || isBlank(cmd.type()) || cmd.payload() == null) {
            throw new NonRecoverableCommandException("Envelope incompleto (eventId, type y payload son obligatorios)");
        }
        if (!cmd.type().equals(expectedType)) {
            throw new NonRecoverableCommandException(
                    "La cola espera comandos " + expectedType + " pero llego " + cmd.type());
        }
    }

    // ------------------------------------------------------------------ comandos
    private void sendEmail(CommandEnvelope cmd) {
        Map<String, Object> p = cmd.payload();
        Object to = p.get("to");
        Object status = p.get("status");
        if (to == null || isBlank(to.toString()) || status == null) {
            throw new NonRecoverableCommandException("EMAIL_SEND requiere payload.to y payload.status");
        }
        String domain = properties.failureEmailDomain();
        if (!domain.isBlank() && to.toString().endsWith("@" + domain)) {
            throw new IllegalStateException("Proveedor de correo no disponible (fallo simulado para probar la DLQ)");
        }
        log.info("EMAIL -> {} | Pedido #{} paso a estado {} (total {}) traceId={}",
                to, p.get("orderId"), status, p.get("total"), cmd.traceId());
    }

    private void printKitchenTicket(CommandEnvelope cmd) {
        Map<String, Object> p = cmd.payload();
        if (p.get("orderId") == null) {
            throw new NonRecoverableCommandException("KITCHEN_TICKET requiere payload.orderId");
        }
        StringJoiner sj = new StringJoiner("\n");
        sj.add("=== COCINA - TICKET ===");
        sj.add("Pedido: #" + p.get("orderId") + "  Cliente: " + p.get("customer"));
        Object items = p.get("items");
        if (items instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> item) {
                    sj.add(" - " + item.get("quantity") + " x " + item.get("productName"));
                }
            }
        }
        sj.add("=======================");
        log.info("TICKET DE COCINA traceId={}\n{}", cmd.traceId(), sj);
    }

    private void generateInvoice(CommandEnvelope cmd) {
        Map<String, Object> p = cmd.payload();
        if (p.get("orderId") == null) {
            throw new NonRecoverableCommandException("INVOICE_GEN requiere payload.orderId");
        }
        log.info("BOLETA B-{} generada | cliente={} total={} emitida={} traceId={}",
                p.get("orderId"), p.get("customer"), p.get("total"), p.get("issuedAt"), cmd.traceId());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
