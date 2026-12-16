package com.cloudoptima.analytics.messaging;

import com.cloudoptima.analytics.dto.ForecastBatchCommand;

/**
 * Interface de publication RabbitMQ pour les jobs batch de prévision 24h.
 */
public interface AnalyticsRabbitProducer {

    void enqueueForecastBatch(ForecastBatchCommand command);
}
