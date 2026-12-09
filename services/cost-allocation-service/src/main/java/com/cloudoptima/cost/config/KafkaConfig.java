package com.cloudoptima.cost.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Value("${cloudoptima.kafka.topics.cost-allocated}")
    private String costAllocatedTopic;

    @Bean
    public NewTopic costAllocatedTopic() {
        return TopicBuilder.name(costAllocatedTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
