package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.domain.CostCenterEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CostCenterRepository extends JpaRepository<CostCenterEntity, Long> {
    Optional<CostCenterEntity> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
}
