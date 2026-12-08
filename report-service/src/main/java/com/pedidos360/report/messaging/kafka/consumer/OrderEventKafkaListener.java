package com.pedidos360.report.messaging.kafka.consumer;

import com.pedidos360.report.messaging.kafka.dto.OrderEventMessage;
import com.pedidos360.report.messaging.kafka.support.KafkaEventValidator;
import com.pedidos360.report.service.ReportService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * CONSUMIDOR Kafka de los eventos de pedidos en report-service. Solo mensajeria (leer, validar, delegar);
 * la logica esta en ReportService.
 *  - group-id propio ("${pedidos360.kafka.groups.main}"): recibe TODOS los eventos aunque otros servicios
 *    (catalog-service) lean el mismo topico con otro group-id.
 *  - concurrency=3: el topico tiene 3 particiones, 3 hilos se las reparten.
 *  - errores: no se capturan aqui; el DefaultErrorHandler reintenta con backoff y luego envia al Dead Letter Topic.
 */
@Component
@ConditionalOnProperty(prefix = "pedidos360.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrderEventKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventKafkaListener.class);

    private final KafkaEventValidator validator;
    private final ReportService service;

    public OrderEventKafkaListener(KafkaEventValidator validator, ReportService service) {
        this.validator = validator;
        this.service = service;
    }

    @KafkaListener(id = "${pedidos360.kafka.groups.main}",
            topics = "${pedidos360.kafka.topics.pedidos}",
            groupId = "${pedidos360.kafka.groups.main}",
            concurrency = "${pedidos360.kafka.consumer.concurrency:3}")
    public void onOrderEvent(ConsumerRecord<String, OrderEventMessage> record) {
        log.info("Kafka recibido topic={} partition={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());
        if (record.value() == null) {
            return;   // tombstone
        }
        service.record(validator.requireValid(record.value()), record.topic(), record.partition(), record.offset());
    }
}
