package com.digitalfix.workorders.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declaración programática de los topics de Kafka con su configuración
 * avanzada ajustada a cada flujo de datos.
 *
 * The event stream feeds both the report and audit consumers. Audit publishes
 * the persisted timeline to a compacted topic for replay and lookup.
 */
@Configuration
public class KafkaConfig {

    public static final String EVENTS_TOPIC = "workorders.events";
    public static final String AUDIT_TIMELINE_TOPIC = "audit.timeline";

    public static final String EVENTS_RETENTION_MS = "1814400000";
    public static final String AUDIT_RETENTION_MS = "1814400000";

    @Bean
    public NewTopic workOrderEventsTopic() {
        return TopicBuilder.name(EVENTS_TOPIC)
                .partitions(3)
                .replicas(3)
                .config(TopicConfig.RETENTION_MS_CONFIG, EVENTS_RETENTION_MS)
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE)
                .build();
    }

    @Bean
    public NewTopic auditTimelineTopic() {
        return TopicBuilder.name(AUDIT_TIMELINE_TOPIC)
                .partitions(3)
                .replicas(3)
                .config(TopicConfig.RETENTION_MS_CONFIG, AUDIT_RETENTION_MS)
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, "compact,delete")
                .build();
    }
}
