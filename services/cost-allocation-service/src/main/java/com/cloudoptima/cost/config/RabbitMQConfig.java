package com.cloudoptima.cost.config;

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

    @Value("${cloudoptima.rabbitmq.queues.recalculate}")
    private String recalculateQueue;

    @Value("${cloudoptima.rabbitmq.queues.recalculate-dlq}")
    private String recalculateDlq;

    @Value("${cloudoptima.rabbitmq.routing-keys.recalculate}")
    private String recalculateRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.recalculate-dlq}")
    private String recalculateDlqRoutingKey;

    @Bean
    public TopicExchange commandsExchange() {
        return new TopicExchange(commandsExchange, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(dlxExchange, true, false);
    }

    @Bean
    public Queue recalculateQueue() {
        return QueueBuilder.durable(recalculateQueue)
                .withArgument("x-dead-letter-exchange", dlxExchange)
                .withArgument("x-dead-letter-routing-key", recalculateDlqRoutingKey)
                .build();
    }

    @Bean
    public Queue recalculateDlq() {
        return QueueBuilder.durable(recalculateDlq).build();
    }

    @Bean
    public Binding recalculateBinding() {
        return BindingBuilder.bind(recalculateQueue())
                .to(commandsExchange())
                .with(recalculateRoutingKey);
    }

    @Bean
    public Binding recalculateDlqBinding() {
        return BindingBuilder.bind(recalculateDlq())
                .to(deadLetterExchange())
                .with(recalculateDlqRoutingKey);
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
