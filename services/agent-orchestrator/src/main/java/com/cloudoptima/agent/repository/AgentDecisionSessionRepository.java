package com.cloudoptima.agent.repository;

import com.cloudoptima.agent.model.AgentDecisionSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AgentDecisionSessionRepository extends JpaRepository<AgentDecisionSession, Long> {

    Optional<AgentDecisionSession> findByCorrelationId(String correlationId);
}
