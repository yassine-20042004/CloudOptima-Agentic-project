package com.cloudoptima.analytics.repository;

import com.cloudoptima.analytics.model.RightsizingRecommendation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RightsizingRecommendationRepository extends JpaRepository<RightsizingRecommendation, Long> {
    List<RightsizingRecommendation> findByOrphanResourceTrue();
    List<RightsizingRecommendation> findByTeamIgnoreCase(String team);
    List<RightsizingRecommendation> findByRiskLevelIgnoreCase(String riskLevel);
    List<RightsizingRecommendation> findByOrphanResourceTrueAndOrphanCategoryIgnoreCase(String orphanCategory);
}
