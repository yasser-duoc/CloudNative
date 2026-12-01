package com.digitalfix.notify.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String DIRECT_EXCHANGE = "cmd.direct";
    public static final String TOPIC_EXCHANGE = "cmd.topic";
    public static final String DLX = "cmd.dead.dlx";
    public static final String EMAIL_QUEUE = "q.cmd.email";
    public static final String DISPATCH_QUEUE = "q.cmd.dispatch";
    public static final String REPORT_QUEUE = "q.cmd.report";
    public static final String EMAIL_DLQ = "q.cmd.email.dlq";
    public static final String DISPATCH_DLQ = "q.cmd.dispatch.dlq";
    public static final String REPORT_DLQ = "q.cmd.report.dlq";

    @Bean
    public DirectExchange commandDirectExchange() {
        return ExchangeBuilder.directExchange(DIRECT_EXCHANGE).durable(true).build();
    }

    @Bean
    public TopicExchange commandTopicExchange() {
        return ExchangeBuilder.topicExchange(TOPIC_EXCHANGE).durable(true).build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(DLX).durable(true).build();
    }

    @Bean
    public Queue emailQueue() {
        return QueueBuilder.durable(EMAIL_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(EMAIL_DLQ).build();
    }

    @Bean
    public Queue dispatchQueue() {
        return QueueBuilder.durable(DISPATCH_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(DISPATCH_DLQ).build();
    }

    @Bean
    public Queue reportQueue() {
        return QueueBuilder.durable(REPORT_QUEUE).deadLetterExchange(DLX).deadLetterRoutingKey(REPORT_DLQ).build();
    }

    @Bean
    public Queue emailDlq() {
        return QueueBuilder.durable(EMAIL_DLQ).build();
    }

    @Bean
    public Queue dispatchDlq() {
        return QueueBuilder.durable(DISPATCH_DLQ).build();
    }

    @Bean
    public Queue reportDlq() {
        return QueueBuilder.durable(REPORT_DLQ).build();
    }

    @Bean
    public Binding emailDirectBinding(Queue emailQueue, DirectExchange commandDirectExchange) {
        return BindingBuilder.bind(emailQueue).to(commandDirectExchange).with("email.send");
    }

    @Bean
    public Binding emailTopicBinding(Queue emailQueue, TopicExchange commandTopicExchange) {
        return BindingBuilder.bind(emailQueue).to(commandTopicExchange).with("email.*");
    }

    @Bean
    public Binding dispatchDirectBinding(Queue dispatchQueue, DirectExchange commandDirectExchange) {
        return BindingBuilder.bind(dispatchQueue).to(commandDirectExchange).with("dispatch.ticket");
    }

    @Bean
    public Binding dispatchTopicBinding(Queue dispatchQueue, TopicExchange commandTopicExchange) {
        return BindingBuilder.bind(dispatchQueue).to(commandTopicExchange).with("dispatch.#");
    }

    @Bean
    public Binding reportDirectBinding(Queue reportQueue, DirectExchange commandDirectExchange) {
        return BindingBuilder.bind(reportQueue).to(commandDirectExchange).with("report.gen");
    }

    @Bean
    public Binding reportTopicBinding(Queue reportQueue, TopicExchange commandTopicExchange) {
        return BindingBuilder.bind(reportQueue).to(commandTopicExchange).with("report.*");
    }

    @Bean
    public Binding emailDlqBinding(Queue emailDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(emailDlq).to(deadLetterExchange).with(EMAIL_DLQ);
    }

    @Bean
    public Binding dispatchDlqBinding(Queue dispatchDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(dispatchDlq).to(deadLetterExchange).with(DISPATCH_DLQ);
    }

    @Bean
    public Binding reportDlqBinding(Queue reportDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(reportDlq).to(deadLetterExchange).with(REPORT_DLQ);
    }

    @Bean
    public MessageConverter messageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }
}
