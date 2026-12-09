package com.cloudoptima.analytics.detector;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.AnomalyDetection;

import java.util.Optional;

/**
 * Interface de détection d'anomalies de coût en temps réel (EF-ANA-01).
 */
public interface AnomalyDetector {

    Optional<AnomalyDetection> detect(NormalizedCostEvent event);
}
