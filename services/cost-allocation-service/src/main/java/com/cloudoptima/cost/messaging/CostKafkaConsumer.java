package com.cloudoptima.cost.messaging;

import com.cloudoptima.cost.dto.NormalizedCostEvent;
import com.cloudoptima.cost.service.CostAllocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CostKafkaConsumer {

    private final CostAllocationService costAllocationService;

    @KafkaListener(topics = "${cloudoptima.kafka.topics.billing-normalized}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeNormalizedCostEvent(NormalizedCostEvent event) {
        log.info("Kafka consumed normalized cost event for resource [{}] team [{}]",
                event.getExternalResourceId(), event.getTeamTag());
        costAllocationService.processCostEvent(event);
    }
}
