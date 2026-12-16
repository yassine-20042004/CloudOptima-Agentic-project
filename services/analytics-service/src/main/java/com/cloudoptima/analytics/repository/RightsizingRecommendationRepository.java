package com.cloudoptima.analytics.repository;

import com.cloudoptima.analytics.model.RightsizingRecommendation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RightsizingRecommendationRepository extends JpaRepository<RightsizingRecommendation, Long> {
    List<RightsizingRecommendation> findByOrphanResourceTrue();
}
