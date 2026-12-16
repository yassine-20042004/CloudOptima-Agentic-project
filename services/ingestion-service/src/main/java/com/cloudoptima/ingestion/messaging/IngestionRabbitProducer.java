package com.cloudoptima.ingestion.messaging;

import com.cloudoptima.ingestion.dto.IngestionJobCommand;

/**
 * Interface de publication RabbitMQ pour l'orchestration asynchrone des tâches de collecte.
 */
public interface IngestionRabbitProducer {

    void enqueueCollectionJob(IngestionJobCommand command);
}
