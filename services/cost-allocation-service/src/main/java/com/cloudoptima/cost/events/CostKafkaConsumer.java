package com.cloudoptima.cost.events;

import com.cloudoptima.cost.api.ApiDtos.IngestCostRecordRequest;
import com.cloudoptima.cost.service.CostAllocationEngineService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Optional Kafka consumer listening for normalized cost events emitted by ingestion-service.
 */
@Component("costEventsKafkaConsumer")
@ConditionalOnProperty(name = "cloudoptima.cost.kafka.enabled", havingValue = "true")
public class CostKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(CostKafkaConsumer.class);

    private final CostAllocationEngineService allocationEngineService;
    private final ObjectMapper objectMapper;

    public CostKafkaConsumer(
            CostAllocationEngineService allocationEngineService,
            ObjectMapper objectMapper
    ) {
        this.allocationEngineService = allocationEngineService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = "${cloudoptima.cost.kafka.topic:cloudoptima.ingestion.costs}",
            groupId = "${spring.kafka.consumer.group-id:cost-allocation-service}"
    )
    public void onCostEvent(String payload) {
        try {
            IngestCostRecordRequest request = objectMapper.readValue(payload, IngestCostRecordRequest.class);
            allocationEngineService.ingestAndAllocate(List.of(request));
        } catch (Exception ex) {
            log.error("Failed to process Kafka cost event payload", ex);
            throw new IllegalStateException("Failed to deserialize or allocate cost event", ex);
        }
    }
}
