package com.cloudoptima.agent.repository;

import com.cloudoptima.agent.model.ImmutableAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ImmutableAuditLogRepository extends JpaRepository<ImmutableAuditLog, Long> {

    Optional<ImmutableAuditLog> findTopByOrderByIdDesc();

    List<ImmutableAuditLog> findByCorrelationIdOrderByTimestampAsc(String correlationId);
}
