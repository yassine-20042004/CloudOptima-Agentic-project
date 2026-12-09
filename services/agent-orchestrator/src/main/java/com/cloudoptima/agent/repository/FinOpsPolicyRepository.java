package com.cloudoptima.agent.repository;

import com.cloudoptima.agent.model.FinOpsPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FinOpsPolicyRepository extends JpaRepository<FinOpsPolicy, Long> {

    List<FinOpsPolicy> findByActiveTrue();
}
