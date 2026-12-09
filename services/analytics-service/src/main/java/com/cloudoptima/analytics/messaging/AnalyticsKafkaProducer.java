package com.cloudoptima.analytics.messaging;

import com.cloudoptima.analytics.dto.AnomalyDetectedEvent;

/**
 * Interface de publication Kafka des anomalies vers le comité d'agents IA.
 */
public interface AnalyticsKafkaProducer {

    void publishAnomalyDetected(AnomalyDetectedEvent event);
}
