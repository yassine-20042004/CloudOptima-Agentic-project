package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.model.CostAllocationRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CostAllocationRepository extends JpaRepository<CostAllocationRecord, Long> {

    List<CostAllocationRecord> findByTeam(String team);
}
