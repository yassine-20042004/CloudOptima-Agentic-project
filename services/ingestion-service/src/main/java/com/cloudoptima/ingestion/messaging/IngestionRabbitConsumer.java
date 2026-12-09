package com.cloudoptima.ingestion.messaging;

import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.IngestionJobCommand;
import com.cloudoptima.ingestion.service.IngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionRabbitConsumer {

    private final IngestionService ingestionService;

    @RabbitListener(queues = "${cloudoptima.rabbitmq.queues.collect}")
    public void handleCollectionCommand(IngestionJobCommand command) {
        log.info("Received RabbitMQ collection command [{}] for provider={} account={}",
                command.getJobId(), command.getProvider(), command.getAccountId());
        ingestionService.triggerCollection(CollectionTriggerRequest.builder()
                .provider(command.getProvider())
                .accountId(command.getAccountId())
                .asyncViaRabbitMq(false)
                .build());
    }
}
