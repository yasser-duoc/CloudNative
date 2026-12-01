package com.digitalfix.audit.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configuración del consumidor Kafka de auditoría. Kafka no tiene DLQ nativa;
 * Spring Kafka la simula: tras agotar los reintentos, los mensajes fallidos se
 * publican al topic DLT dedicado a este consumidor.
 */
@Configuration
public class KafkaConfig {

    public static final String AUDIT_TOPIC = "workorders.events";
    public static final String AUDIT_GROUP_ID = "ms-digitalfix-audit";
    public static final String AUDIT_DLT_TOPIC = "workorders.events.ms-digitalfix-audit.DLT";
    public static final String AUDIT_TIMELINE_TOPIC = "audit.timeline";

    private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);

    @Bean
    public NewTopic auditDeadLetterTopic() {
        return TopicBuilder.name(AUDIT_DLT_TOPIC)
                .partitions(3)
                .replicas(3)
                .config(TopicConfig.RETENTION_MS_CONFIG, "1209600000")
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE)
                .build();
    }

    @Bean
    public NewTopic auditTimelineTopic() {
        return TopicBuilder.name(AUDIT_TIMELINE_TOPIC)
                .partitions(3)
                .replicas(3)
                .config(TopicConfig.RETENTION_MS_CONFIG, "1814400000")
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, "compact,delete")
                .build();
    }

    @Bean
    public CommonErrorHandler auditErrorHandler(KafkaTemplate<String, Object> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> {
                    log.error("Mensaje {} enviado a DLQ tras agotar reintentos: {}",
                            record.key(), exception.getMessage());
                    return new org.apache.kafka.common.TopicPartition(
                    AUDIT_DLT_TOPIC, record.partition());
                });
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
    }
}
