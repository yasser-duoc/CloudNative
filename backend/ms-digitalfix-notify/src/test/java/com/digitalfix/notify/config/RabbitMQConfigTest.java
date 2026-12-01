package com.digitalfix.notify.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica la topología declarada en RabbitMQ: colas, exchanges, DLQs,
 * argumentos de dead-letter y bindings con sus routing keys.
 */
class RabbitMQConfigTest {

    private final RabbitMQConfig config = new RabbitMQConfig();

    private void assertDeadLettered(Queue queue, String expectedDlq) {
        assertThat(queue.getArguments())
                .containsEntry("x-dead-letter-exchange", RabbitMQConfig.DLX)
                .containsEntry("x-dead-letter-routing-key", expectedDlq);
    }

    @Test
    void declaresDurableCommandExchangesAndDlx() {
        DirectExchange direct = config.commandDirectExchange();
        TopicExchange topic = config.commandTopicExchange();
        DirectExchange dlx = config.deadLetterExchange();

        assertThat(direct.getName()).isEqualTo(RabbitMQConfig.DIRECT_EXCHANGE);
        assertThat(direct.isDurable()).isTrue();
        assertThat(topic.getName()).isEqualTo(RabbitMQConfig.TOPIC_EXCHANGE);
        assertThat(topic.isDurable()).isTrue();
        assertThat(dlx.getName()).isEqualTo(RabbitMQConfig.DLX);
    }

    @Test
    void declaresThreeCommandQueuesWithTheirDlqs() {
        assertThat(config.emailQueue().getName()).isEqualTo(RabbitMQConfig.EMAIL_QUEUE);
        assertThat(config.dispatchQueue().getName()).isEqualTo(RabbitMQConfig.DISPATCH_QUEUE);
        assertThat(config.reportQueue().getName()).isEqualTo(RabbitMQConfig.REPORT_QUEUE);
        assertDeadLettered(config.emailQueue(), RabbitMQConfig.EMAIL_DLQ);
        assertDeadLettered(config.dispatchQueue(), RabbitMQConfig.DISPATCH_DLQ);
        assertDeadLettered(config.reportQueue(), RabbitMQConfig.REPORT_DLQ);
    }

    @Test
    void declaresDlqQueuesWithoutDeadLettering() {
        assertThat(config.emailDlq().getArguments()).doesNotContainKey("x-dead-letter-exchange");
        assertThat(config.dispatchDlq().getArguments()).doesNotContainKey("x-dead-letter-exchange");
        assertThat(config.reportDlq().getArguments()).doesNotContainKey("x-dead-letter-exchange");
    }

    @Test
    void bindsCommandQueuesToDirectAndTopicExchanges() {
        DirectExchange direct = config.commandDirectExchange();
        TopicExchange topic = config.commandTopicExchange();

        Binding emailDirect = config.emailDirectBinding(config.emailQueue(), direct);
        Binding emailTopic = config.emailTopicBinding(config.emailQueue(), topic);
        Binding dispatchDirect = config.dispatchDirectBinding(config.dispatchQueue(), direct);
        Binding dispatchTopic = config.dispatchTopicBinding(config.dispatchQueue(), topic);
        Binding reportDirect = config.reportDirectBinding(config.reportQueue(), direct);
        Binding reportTopic = config.reportTopicBinding(config.reportQueue(), topic);

        assertThat(emailDirect.getExchange()).isEqualTo(RabbitMQConfig.DIRECT_EXCHANGE);
        assertThat(emailDirect.getRoutingKey()).isEqualTo("email.send");
        assertThat(emailTopic.getRoutingKey()).isEqualTo("email.*");
        assertThat(dispatchDirect.getRoutingKey()).isEqualTo("dispatch.ticket");
        assertThat(dispatchTopic.getRoutingKey()).isEqualTo("dispatch.#");
        assertThat(reportDirect.getRoutingKey()).isEqualTo("report.gen");
        assertThat(reportTopic.getRoutingKey()).isEqualTo("report.*");
    }

    @Test
    void bindsDlqQueuesToDlxWithTheirOwnRoutingKeys() {
        DirectExchange dlx = config.deadLetterExchange();

        Binding email = config.emailDlqBinding(config.emailDlq(), dlx);
        Binding dispatch = config.dispatchDlqBinding(config.dispatchDlq(), dlx);
        Binding report = config.reportDlqBinding(config.reportDlq(), dlx);

        assertThat(email.getRoutingKey()).isEqualTo(RabbitMQConfig.EMAIL_DLQ);
        assertThat(dispatch.getRoutingKey()).isEqualTo(RabbitMQConfig.DISPATCH_DLQ);
        assertThat(report.getRoutingKey()).isEqualTo(RabbitMQConfig.REPORT_DLQ);
    }
}
