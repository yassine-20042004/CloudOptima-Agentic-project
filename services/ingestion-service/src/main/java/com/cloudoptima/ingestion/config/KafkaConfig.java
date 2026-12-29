package com.cloudoptima.ingestion.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Value("${cloudoptima.kafka.topics.billing-normalized}")
    private String billingNormalizedTopic;

    @Value("${cloudoptima.kafka.topics.billing-updated:cloudoptima.billing.updated}")
    private String billingUpdatedTopic;

    @Value("${cloudoptima.kafka.topics.metrics-raw}")
    private String metricsRawTopic;

    @Value("${cloudoptima.kafka.topics.ingestion-dlq}")
    private String ingestionDlqTopic;

    @Value("${cloudoptima.kafka.topics.ingestion-status:cloudoptima.ingestion.status}")
    private String ingestionStatusTopic;

    @Bean
    public NewTopic billingNormalizedTopic() {
        return TopicBuilder.name(billingNormalizedTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic billingUpdatedTopic() {
        return TopicBuilder.name(billingUpdatedTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic metricsRawTopic() {
        return TopicBuilder.name(metricsRawTopic)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic ingestionDlqTopic() {
        return TopicBuilder.name(ingestionDlqTopic)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic ingestionStatusTopic() {
        return TopicBuilder.name(ingestionStatusTopic)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
