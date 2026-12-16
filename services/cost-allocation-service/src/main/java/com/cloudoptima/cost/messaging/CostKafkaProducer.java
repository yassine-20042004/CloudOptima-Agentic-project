package com.cloudoptima.cost.messaging;

import com.cloudoptima.cost.dto.CostAllocatedEvent;

/**
 * Interface de publication Kafka des événements d'allocation budgétaire.
 */
public interface CostKafkaProducer {

    void publishCostAllocated(CostAllocatedEvent event);
}
