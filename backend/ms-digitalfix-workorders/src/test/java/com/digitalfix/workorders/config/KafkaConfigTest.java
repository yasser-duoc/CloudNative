package com.digitalfix.workorders.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica la configuración avanzada de los topics: particiones, factor de
 * replicación, retención y política de limpieza por flujo.
 */
class KafkaConfigTest {

    private final KafkaConfig config = new KafkaConfig();

    @Test
    void workOrderEventsTopicKeepsLongRetentionForReplay() {
        NewTopic topic = config.workOrderEventsTopic();

        assertThat(topic.name()).isEqualTo("workorders.events");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 3);
        assertThat(topic.configs())
                .containsEntry(TopicConfig.RETENTION_MS_CONFIG, KafkaConfig.EVENTS_RETENTION_MS)
                .containsEntry(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE);
    }

    @Test
    void auditTimelineTopicUsesCompactionAndLongRetention() {
        NewTopic topic = config.auditTimelineTopic();

        assertThat(topic.name()).isEqualTo("audit.timeline");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 3);
        assertThat(topic.configs())
                .containsEntry(TopicConfig.RETENTION_MS_CONFIG, KafkaConfig.AUDIT_RETENTION_MS)
                .containsEntry(TopicConfig.CLEANUP_POLICY_CONFIG, "compact,delete");
    }
}
