package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.domain.AllocationSource;
import com.cloudoptima.cost.domain.CostAllocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface CostAllocationRepository extends JpaRepository<CostAllocationEntity, Long> {
    @Modifying
    @Query("delete from CostAllocationEntity a where a.costRecord.id = :recordId")
    void deleteByCostRecordId(@Param("recordId") Long recordId);

    @Query("select distinct a.costRecord.id from CostAllocationEntity a where a.allocationSource = :source")
    List<Long> findCostRecordIdsByAllocationSource(@Param("source") AllocationSource source);

    @Query("select coalesce(sum(a.allocatedAmount), 0) from CostAllocationEntity a where upper(a.costCenterCode) = upper(:code)")
    BigDecimal sumAllocatedAmountByCostCenterCode(@Param("code") String code);

    @Query("select a from CostAllocationEntity a join fetch a.costRecord r " +
            "where (:team is null or lower(a.team) = lower(:team)) " +
            "and (:product is null or lower(a.product) = lower(:product)) " +
            "and (:environment is null or lower(a.environment) = lower(:environment)) " +
            "and (:costCenterCode is null or lower(a.costCenterCode) = lower(:costCenterCode)) " +
            "and (:provider is null or r.provider = :provider) " +
            "and (:from is null or r.periodStart >= :from) " +
            "and (:to is null or r.periodEnd <= :to) " +
            "order by r.periodStart, r.id, a.id")
    List<CostAllocationEntity> findFiltered(@Param("team") String team,
            @Param("product") String product, @Param("environment") String environment,
            @Param("costCenterCode") String costCenterCode,
            @Param("provider") com.cloudoptima.cost.domain.CloudProviderType provider,
            @Param("from") Instant from, @Param("to") Instant to);
}
