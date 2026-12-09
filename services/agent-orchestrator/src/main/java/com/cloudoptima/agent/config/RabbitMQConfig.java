package com.cloudoptima.agent.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.dlx}")
    private String dlxExchange;

    @Value("${cloudoptima.rabbitmq.queues.approval}")
    private String approvalQueue;

    @Value("${cloudoptima.rabbitmq.queues.approval-dlq}")
    private String approvalDlq;

    @Value("${cloudoptima.rabbitmq.queues.notification}")
    private String notificationQueue;

    @Value("${cloudoptima.rabbitmq.queues.notification-dlq}")
    private String notificationDlq;

    @Value("${cloudoptima.rabbitmq.routing-keys.approval}")
    private String approvalRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.approval-dlq}")
    private String approvalDlqRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.notification}")
    private String notificationRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.notification-dlq}")
    private String notificationDlqRoutingKey;

    @Bean
    public TopicExchange commandsExchange() {
        return new TopicExchange(commandsExchange, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(dlxExchange, true, false);
    }

    @Bean
    public Queue approvalQueue() {
        return QueueBuilder.durable(approvalQueue)
                .withArgument("x-dead-letter-exchange", dlxExchange)
                .withArgument("x-dead-letter-routing-key", approvalDlqRoutingKey)
                .build();
    }

    @Bean
    public Queue approvalDlq() {
        return QueueBuilder.durable(approvalDlq).build();
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(notificationQueue)
                .withArgument("x-dead-letter-exchange", dlxExchange)
                .withArgument("x-dead-letter-routing-key", notificationDlqRoutingKey)
                .build();
    }

    @Bean
    public Queue notificationDlq() {
        return QueueBuilder.durable(notificationDlq).build();
    }

    @Bean
    public Binding approvalBinding() {
        return BindingBuilder.bind(approvalQueue()).to(commandsExchange()).with(approvalRoutingKey);
    }

    @Bean
    public Binding approvalDlqBinding() {
        return BindingBuilder.bind(approvalDlq()).to(deadLetterExchange()).with(approvalDlqRoutingKey);
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(commandsExchange()).with(notificationRoutingKey);
    }

    @Bean
    public Binding notificationDlqBinding() {
        return BindingBuilder.bind(notificationDlq()).to(deadLetterExchange()).with(notificationDlqRoutingKey);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        admin.setIgnoreDeclarationExceptions(true);
        return admin;
    }
}
