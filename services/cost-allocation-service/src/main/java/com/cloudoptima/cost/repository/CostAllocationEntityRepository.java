package com.cloudoptima.cost.repository;

import com.cloudoptima.cost.domain.AllocationSource;
import com.cloudoptima.cost.domain.CloudProviderType;
import com.cloudoptima.cost.domain.CostAllocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Repository
public interface CostAllocationEntityRepository extends JpaRepository<CostAllocationEntity, Long> {

    @Query("SELECT DISTINCT a.costRecord.id FROM CostAllocationEntity a WHERE a.allocationSource = :source")
    List<Long> findCostRecordIdsByAllocationSource(@Param("source") AllocationSource source);

    @Modifying
    @Query("DELETE FROM CostAllocationEntity a WHERE a.costRecord.id = :costRecordId")
    void deleteByCostRecordId(@Param("costRecordId") Long costRecordId);

    @Query("SELECT COALESCE(SUM(a.allocatedAmount), 0) FROM CostAllocationEntity a WHERE UPPER(a.costCenterCode) = UPPER(:costCenterCode)")
    BigDecimal sumAllocatedAmountByCostCenterCode(@Param("costCenterCode") String costCenterCode);

    @Query("""
            SELECT a FROM CostAllocationEntity a
            JOIN FETCH a.costRecord r
            WHERE (:team IS NULL OR LOWER(a.team) = LOWER(:team))
              AND (:product IS NULL OR LOWER(a.product) = LOWER(:product))
              AND (:environment IS NULL OR LOWER(a.environment) = LOWER(:environment))
              AND (:costCenterCode IS NULL OR UPPER(a.costCenterCode) = UPPER(:costCenterCode))
              AND (:provider IS NULL OR r.provider = :provider)
              AND (:periodStart IS NULL OR r.periodEnd >= :periodStart)
              AND (:periodEnd IS NULL OR r.periodStart <= :periodEnd)
            ORDER BY r.periodStart DESC, a.id DESC
            """)
    List<CostAllocationEntity> findFiltered(
            @Param("team") String team,
            @Param("product") String product,
            @Param("environment") String environment,
            @Param("costCenterCode") String costCenterCode,
            @Param("provider") CloudProviderType provider,
            @Param("periodStart") Instant periodStart,
            @Param("periodEnd") Instant periodEnd
    );
}
