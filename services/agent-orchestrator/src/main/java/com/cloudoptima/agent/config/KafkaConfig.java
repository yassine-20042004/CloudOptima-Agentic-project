package com.cloudoptima.agent.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Value("${cloudoptima.kafka.topics.telemetry-signals}")
    private String telemetrySignalsTopic;

    @Value("${cloudoptima.kafka.topics.proposals}")
    private String proposalsTopic;

    @Value("${cloudoptima.kafka.topics.decisions}")
    private String decisionsTopic;

    @Value("${cloudoptima.kafka.topics.audit-events}")
    private String auditEventsTopic;

    @Bean
    public NewTopic telemetrySignalsTopic() {
        return TopicBuilder.name(telemetrySignalsTopic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic proposalsTopic() {
        return TopicBuilder.name(proposalsTopic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic decisionsTopic() {
        return TopicBuilder.name(decisionsTopic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic auditEventsTopic() {
        return TopicBuilder.name(auditEventsTopic).partitions(3).replicas(1).build();
    }
}
