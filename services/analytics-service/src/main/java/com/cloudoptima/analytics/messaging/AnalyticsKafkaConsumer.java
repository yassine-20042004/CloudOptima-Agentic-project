package com.cloudoptima.analytics.messaging;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsKafkaConsumer {

    private final AnalyticsService analyticsService;

    @KafkaListener(topics = "${cloudoptima.kafka.topics.billing-normalized}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeNormalizedEvent(NormalizedCostEvent event) {
        log.info("Kafka consumed event for analytics evaluation: resource=[{}]", event.getExternalResourceId());
        analyticsService.analyzeNormalizedEvent(event);
    }
}
