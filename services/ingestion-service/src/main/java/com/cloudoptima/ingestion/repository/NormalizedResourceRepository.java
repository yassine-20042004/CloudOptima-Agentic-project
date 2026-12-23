package com.cloudoptima.ingestion.repository;

import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NormalizedResourceRepository extends JpaRepository<NormalizedResourceRecord, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<NormalizedResourceRecord> findByIdempotencyKey(String idempotencyKey);

    List<NormalizedResourceRecord> findByProvider(CloudProvider provider);
}
