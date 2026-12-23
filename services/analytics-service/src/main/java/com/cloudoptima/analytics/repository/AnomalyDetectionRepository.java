package com.cloudoptima.analytics.repository;

import com.cloudoptima.analytics.model.AnomalyDetection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AnomalyDetectionRepository extends JpaRepository<AnomalyDetection, Long> {
    List<AnomalyDetection> findBySeverityIgnoreCase(String severity);
    List<AnomalyDetection> findByTeamIgnoreCase(String team);
    List<AnomalyDetection> findByAlgorithmIgnoreCase(String algorithm);
}
