package com.cloudoptima.analytics.repository;

import com.cloudoptima.analytics.model.CostForecast;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CostForecastRepository extends JpaRepository<CostForecast, Long> {
    List<CostForecast> findByTeamIgnoreCase(String team);
}
