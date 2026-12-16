package com.cloudoptima.ingestion.messaging;

import com.cloudoptima.ingestion.dto.NormalizedCostEvent;

/**
 * Interface de publication Kafka des événements normalisés de facturation et télémétrie.
 */
public interface IngestionKafkaProducer {

    void publishNormalizedCostEvent(NormalizedCostEvent event);
}
