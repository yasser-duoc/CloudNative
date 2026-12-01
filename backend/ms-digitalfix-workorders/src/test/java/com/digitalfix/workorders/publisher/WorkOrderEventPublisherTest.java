package com.digitalfix.workorders.publisher;

import com.digitalfix.workorders.config.KafkaConfig;
import com.digitalfix.workorders.config.RabbitMQConfig;
import com.digitalfix.workorders.event.WorkOrderEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * La mensajería es best-effort: un fallo del broker nunca debe propagarse
 * y afectar la lógica de negocio de las órdenes.
 */
@ExtendWith(MockitoExtension.class)
class WorkOrderEventPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Mock
    private KafkaTemplate<String, WorkOrderEvent> kafkaTemplate;

    @InjectMocks
    private WorkOrderEventPublisher publisher;

    @BeforeEach
    void configureKafkaTemplate() {
        when(kafkaTemplate.send(anyString(), anyString(), any(WorkOrderEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    private WorkOrderEvent event(String eventType) {
        return new WorkOrderEvent(
                "evt-1", eventType, 10L, "CREADA",
                "Cliente Test", null, "tester@digitalfix.cl", Instant.now());
    }

    @Test
    void publishesCreatedEventToRabbitAndSharedKafkaTopic() {
        WorkOrderEvent event = event(WorkOrderEvent.TYPE_CREATED);

        publisher.publish(event);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DIRECT_EXCHANGE), eq(RabbitMQConfig.EMAIL_ROUTING_KEY), eq(event));
        verify(kafkaTemplate).send(KafkaConfig.EVENTS_TOPIC, event.eventId(), event);
    }

    @Test
    void publishesStatusChangedEventToStatusRoutingKey() {
        WorkOrderEvent event = event(WorkOrderEvent.TYPE_STATUS_CHANGED);

        publisher.publish(event);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DIRECT_EXCHANGE), eq(RabbitMQConfig.EMAIL_ROUTING_KEY), eq(event));
    }

    @Test
    void publishesCompletedEventToCompletedRoutingKey() {
        WorkOrderEvent event = new WorkOrderEvent(
                "evt-1", WorkOrderEvent.TYPE_COMPLETED, 10L, "CERRADA",
                "Cliente Test", null, "tester@digitalfix.cl", Instant.now());

        publisher.publish(event);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.DIRECT_EXCHANGE), eq(RabbitMQConfig.EMAIL_ROUTING_KEY), eq(event));
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.TOPIC_EXCHANGE), eq(RabbitMQConfig.REPORT_ROUTING_KEY), eq(event));
    }

    @Test
    void brokerFailureDoesNotAffectBusinessLogic() {
        WorkOrderEvent event = event(WorkOrderEvent.TYPE_CREATED);
        doThrow(new AmqpException("connection refused"))
                .when(rabbitTemplate).convertAndSend(any(String.class), any(String.class), any(Object.class));

        assertThatCode(() -> publisher.publish(event))
                .doesNotThrowAnyException();

        verify(kafkaTemplate).send(KafkaConfig.EVENTS_TOPIC, event.eventId(), event);
    }
}
