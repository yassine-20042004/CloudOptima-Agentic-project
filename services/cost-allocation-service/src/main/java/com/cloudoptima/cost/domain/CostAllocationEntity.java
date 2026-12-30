package com.cloudoptima.cost.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Imputed cost line item attributing a percentage of a CloudCostRecord to a business unit.
 */
@Entity
@Table(
        name = "cost_allocation_lines",
        indexes = {
                @Index(name = "idx_allocations_team", columnList = "team"),
                @Index(name = "idx_allocations_cost_center", columnList = "costCenterCode"),
                @Index(name = "idx_allocations_source", columnList = "allocationSource")
        }
)
public class CostAllocationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cost_record_id", nullable = false)
    private CloudCostRecordEntity costRecord;

    @Column(nullable = false, length = 80)
    private String team;

    @Column(nullable = false, length = 80)
    private String product;

    @Column(nullable = false, length = 40)
    private String environment;

    @Column(nullable = false, length = 64)
    private String costCenterCode;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal allocationPercentage;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal allocatedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AllocationSource allocationSource;

    @Column(length = 120)
    private String ruleName;

    @Column(nullable = false, updatable = false)
    private Instant allocatedAt;

    @PrePersist
    void onCreate() {
        if (allocatedAt == null) {
            allocatedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public CloudCostRecordEntity getCostRecord() {
        return costRecord;
    }

    public void setCostRecord(CloudCostRecordEntity costRecord) {
        this.costRecord = costRecord;
    }

    public String getTeam() {
        return team;
    }

    public void setTeam(String team) {
        this.team = team;
    }

    public String getProduct() {
        return product;
    }

    public void setProduct(String product) {
        this.product = product;
    }

    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    public String getCostCenterCode() {
        return costCenterCode;
    }

    public void setCostCenterCode(String costCenterCode) {
        this.costCenterCode = costCenterCode;
    }

    public BigDecimal getAllocationPercentage() {
        return allocationPercentage;
    }

    public void setAllocationPercentage(BigDecimal allocationPercentage) {
        this.allocationPercentage = allocationPercentage;
    }

    public BigDecimal getAllocatedAmount() {
        return allocatedAmount;
    }

    public void setAllocatedAmount(BigDecimal allocatedAmount) {
        this.allocatedAmount = allocatedAmount;
    }

    public AllocationSource getAllocationSource() {
        return allocationSource;
    }

    public void setAllocationSource(AllocationSource allocationSource) {
        this.allocationSource = allocationSource;
    }

    public String getRuleName() {
        return ruleName;
    }

    public void setRuleName(String ruleName) {
        this.ruleName = ruleName;
    }

    public Instant getAllocatedAt() {
        return allocatedAt;
    }

    public void setAllocatedAt(Instant allocatedAt) {
        this.allocatedAt = allocatedAt;
    }
}
