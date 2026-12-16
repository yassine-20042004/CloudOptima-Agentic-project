package com.cloudoptima.analytics.forecaster;

import com.cloudoptima.analytics.model.CostForecast;
import java.util.List;

/**
 * Interface de prévision des coûts à horizon 24h (EF-ANA-02).
 */
public interface CostForecaster {

    CostForecast forecast24h(String team, List<Double> historicalDailyCosts);
}
