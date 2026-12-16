package com.cloudoptima.ingestion.repository;

import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IngestionCheckpointRepository extends JpaRepository<IngestionCheckpoint, Long> {

    Optional<IngestionCheckpoint> findByAccountId(String accountId);
}
