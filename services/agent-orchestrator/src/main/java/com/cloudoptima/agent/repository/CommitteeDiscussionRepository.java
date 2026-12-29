package com.cloudoptima.agent.repository;

import com.cloudoptima.agent.model.CommitteeDiscussionMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommitteeDiscussionRepository extends JpaRepository<CommitteeDiscussionMessage, Long> {

    List<CommitteeDiscussionMessage> findByCorrelationIdOrderByRoundNumberAscTimestampAsc(String correlationId);
}
