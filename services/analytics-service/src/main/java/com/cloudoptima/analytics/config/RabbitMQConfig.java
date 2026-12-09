package com.cloudoptima.analytics.config;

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

    @Value("${cloudoptima.rabbitmq.queues.forecast}")
    private String forecastQueue;

    @Value("${cloudoptima.rabbitmq.queues.forecast-dlq}")
    private String forecastDlq;

    @Value("${cloudoptima.rabbitmq.routing-keys.forecast}")
    private String forecastRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.forecast-dlq}")
    private String forecastDlqRoutingKey;

    @Bean
    public TopicExchange commandsExchange() {
        return new TopicExchange(commandsExchange, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(dlxExchange, true, false);
    }

    @Bean
    public Queue forecastQueue() {
        return QueueBuilder.durable(forecastQueue)
                .withArgument("x-dead-letter-exchange", dlxExchange)
                .withArgument("x-dead-letter-routing-key", forecastDlqRoutingKey)
                .build();
    }

    @Bean
    public Queue forecastDlq() {
        return QueueBuilder.durable(forecastDlq).build();
    }

    @Bean
    public Binding forecastBinding() {
        return BindingBuilder.bind(forecastQueue())
                .to(commandsExchange())
                .with(forecastRoutingKey);
    }

    @Bean
    public Binding forecastDlqBinding() {
        return BindingBuilder.bind(forecastDlq())
                .to(deadLetterExchange())
                .with(forecastDlqRoutingKey);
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
