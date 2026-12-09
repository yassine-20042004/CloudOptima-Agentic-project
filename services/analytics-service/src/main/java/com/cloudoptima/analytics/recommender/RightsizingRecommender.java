package com.cloudoptima.analytics.recommender;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.RightsizingRecommendation;

import java.util.Optional;

/**
 * Interface d'identification des ressources orphelines et de génération de recommandations de rightsizing (EF-ANA-03, EF-ANA-05).
 */
public interface RightsizingRecommender {

    Optional<RightsizingRecommendation> evaluate(NormalizedCostEvent event);
}
