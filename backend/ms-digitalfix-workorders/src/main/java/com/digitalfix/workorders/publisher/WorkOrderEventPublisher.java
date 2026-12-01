package com.digitalfix.workorders.publisher;

import com.digitalfix.workorders.config.KafkaConfig;
import com.digitalfix.workorders.config.RabbitMQConfig;
import com.digitalfix.workorders.event.WorkOrderEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica los eventos de órdenes de trabajo a dos canales desacoplados:
 *
 * RabbitMQ handles work commands, while Kafka carries one event stream for
 * both audit and reporting consumers.
 *
 * La publicación es best-effort: un fallo del broker no revierte ni afecta la lógica de órdenes.
 */
@Component
public class WorkOrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(WorkOrderEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final KafkaTemplate<String, WorkOrderEvent> kafkaTemplate;

    public WorkOrderEventPublisher(RabbitTemplate rabbitTemplate,
                                   KafkaTemplate<String, WorkOrderEvent> kafkaTemplate) {
        this.rabbitTemplate = rabbitTemplate;
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(WorkOrderEvent event) {
        publishRabbit(RabbitMQConfig.DIRECT_EXCHANGE, RabbitMQConfig.EMAIL_ROUTING_KEY, event);
        if ("ASIGNADA".equals(event.status())) {
            publishRabbit(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.DISPATCH_ROUTING_KEY, event);
        }
        if ("CERRADA".equals(event.status())) {
            publishRabbit(RabbitMQConfig.TOPIC_EXCHANGE, RabbitMQConfig.REPORT_ROUTING_KEY, event);
        }
        try {
            kafkaTemplate.send(KafkaConfig.EVENTS_TOPIC, event.eventId(), event)
                    .whenComplete((result, failure) -> {
                        if (failure != null) {
                            log.error("Error publicando evento {} en Kafka: {}",
                                    event.eventId(), failure.getMessage(), failure);
                        }
                    });
        } catch (RuntimeException ex) {
            log.error("Error publicando evento {} en Kafka: {}", event.eventId(), ex.getMessage(), ex);
        }
    }

    private void publishRabbit(String exchange, String routingKey, WorkOrderEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
        } catch (AmqpException ex) {
            log.error("Error publicando evento {} a RabbitMQ ({}): {}",
                    event.eventId(), routingKey, ex.getMessage(), ex);
        }
    }
}
