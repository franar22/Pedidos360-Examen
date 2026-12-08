package com.pedidos360.order.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cliente RabbitMQ de order-service (solo PRODUCTOR de comandos).
 *  - Mensajes en JSON (Jackson2JsonMessageConverter con el ObjectMapper de Spring: fechas ISO-8601).
 *  - mandatory=true + ReturnsCallback: si un comando no llega a ninguna cola (topologia borrada) queda en el log
 *    en vez de perderse en silencio.
 *  - Publisher confirms (spring.rabbitmq.publisher-confirm-type=correlated): el broker confirma cada mensaje.
 * Host, puerto y credenciales vienen de spring.rabbitmq.* (variables de entorno).
 * La direccion del clúster se pasa como spring.rabbitmq.addresses=rabbit1:5672,rabbit2:5672: si un nodo cae,
 * el cliente se conecta al otro.
 */
@Configuration
@ConditionalOnProperty(prefix = "pedidos360.rabbit", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitClientConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitClientConfig.class);

    @Bean
    public MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter rabbitMessageConverter) {
        if (connectionFactory instanceof CachingConnectionFactory caching) {
            caching.setPublisherReturns(true);
        }
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(rabbitMessageConverter);
        template.setMandatory(true);
        template.setReturnsCallback(returned -> {
            Message m = returned.getMessage();
            log.error("RabbitMQ: comando SIN RUTA exchange={} routingKey={} replyText={} body={}",
                    returned.getExchange(), returned.getRoutingKey(), returned.getReplyText(),
                    new String(m.getBody()));
        });
        template.setConfirmCallback((correlation, ack, cause) -> {
            if (!ack) {
                log.error("RabbitMQ: el broker NO confirmo el mensaje id={} causa={}",
                        correlation == null ? null : correlation.getId(), cause);
            }
        });
        return template;
    }
}
