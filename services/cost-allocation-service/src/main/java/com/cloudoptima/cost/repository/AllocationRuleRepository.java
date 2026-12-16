package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.domain.AllocationRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AllocationRuleRepository extends JpaRepository<AllocationRuleEntity, Long> {
    List<AllocationRuleEntity> findByActiveTrueOrderByPriorityAscIdAsc();
    List<AllocationRuleEntity> findAllByOrderByPriorityAscIdAsc();
    boolean existsByNameIgnoreCase(String name);
}
