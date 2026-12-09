package com.cloudoptima.ingestion.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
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

    @Value("${cloudoptima.rabbitmq.queues.collect}")
    private String collectQueue;

    @Value("${cloudoptima.rabbitmq.queues.collect-dlq}")
    private String collectDlq;

    @Value("${cloudoptima.rabbitmq.routing-keys.collect}")
    private String collectRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.collect-dlq}")
    private String collectDlqRoutingKey;

    @Bean
    public TopicExchange commandsExchange() {
        return new TopicExchange(commandsExchange, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(dlxExchange, true, false);
    }

    @Bean
    public Queue ingestionCollectQueue() {
        return QueueBuilder.durable(collectQueue)
                .withArgument("x-dead-letter-exchange", dlxExchange)
                .withArgument("x-dead-letter-routing-key", collectDlqRoutingKey)
                .build();
    }

    @Bean
    public Queue ingestionCollectDlq() {
        return QueueBuilder.durable(collectDlq).build();
    }

    @Bean
    public Binding ingestionCollectBinding() {
        return BindingBuilder.bind(ingestionCollectQueue())
                .to(commandsExchange())
                .with(collectRoutingKey);
    }

    @Bean
    public Binding ingestionCollectDlqBinding() {
        return BindingBuilder.bind(ingestionCollectDlq())
                .to(deadLetterExchange())
                .with(collectDlqRoutingKey);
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
