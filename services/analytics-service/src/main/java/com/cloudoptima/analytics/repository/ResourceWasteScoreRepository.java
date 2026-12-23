package com.cloudoptima.analytics.repository;

import com.cloudoptima.analytics.model.ResourceWasteScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ResourceWasteScoreRepository extends JpaRepository<ResourceWasteScore, Long> {
    List<ResourceWasteScore> findByTeamIgnoreCase(String team);
}
