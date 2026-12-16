package com.cloudoptima.cost.messaging;

import com.cloudoptima.cost.dto.CostRecalculationCommand;

/**
 * Interface de publication RabbitMQ pour les recalculs asynchrones d'imputation de coûts.
 */
public interface CostRabbitProducer {

    void enqueueRecalculation(CostRecalculationCommand command);
}
