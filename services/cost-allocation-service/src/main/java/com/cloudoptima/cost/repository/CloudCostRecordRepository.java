package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.domain.CloudCostRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CloudCostRecordRepository extends JpaRepository<CloudCostRecordEntity, Long> {
    Optional<CloudCostRecordEntity> findByIdempotencyKey(String idempotencyKey);
}
