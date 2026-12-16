package com.cloudoptima.cost.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Configurable rule for smart tag inference, resource pattern matching, or shared-cost splitting.
 */
@Entity
@Table(name = "allocation_rules")
public class AllocationRuleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String name;

    @Column(nullable = false)
    private int priority = 100;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AllocationStrategy strategy;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CloudProviderType matchProvider;

    @Column(length = 80)
    private String matchResourceType;

    @Column(length = 120)
    private String matchResourcePrefix;

    @Column(length = 80)
    private String matchTagKey;

    @Column(length = 120)
    private String matchTagValue;

    @Column(length = 80)
    private String targetTeam;

    @Column(length = 80)
    private String targetProduct;

    @Column(length = 40)
    private String targetEnvironment;

    @Column(length = 64)
    private String costCenterCode;

    @Column(length = 4000)
    private String splitAllocationsJson;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public AllocationStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(AllocationStrategy strategy) {
        this.strategy = strategy;
    }

    public CloudProviderType getMatchProvider() {
        return matchProvider;
    }

    public void setMatchProvider(CloudProviderType matchProvider) {
        this.matchProvider = matchProvider;
    }

    public String getMatchResourceType() {
        return matchResourceType;
    }

    public void setMatchResourceType(String matchResourceType) {
        this.matchResourceType = matchResourceType;
    }

    public String getMatchResourcePrefix() {
        return matchResourcePrefix;
    }

    public void setMatchResourcePrefix(String matchResourcePrefix) {
        this.matchResourcePrefix = matchResourcePrefix;
    }

    public String getMatchTagKey() {
        return matchTagKey;
    }

    public void setMatchTagKey(String matchTagKey) {
        this.matchTagKey = matchTagKey;
    }

    public String getMatchTagValue() {
        return matchTagValue;
    }

    public void setMatchTagValue(String matchTagValue) {
        this.matchTagValue = matchTagValue;
    }

    public String getTargetTeam() {
        return targetTeam;
    }

    public void setTargetTeam(String targetTeam) {
        this.targetTeam = targetTeam;
    }

    public String getTargetProduct() {
        return targetProduct;
    }

    public void setTargetProduct(String targetProduct) {
        this.targetProduct = targetProduct;
    }

    public String getTargetEnvironment() {
        return targetEnvironment;
    }

    public void setTargetEnvironment(String targetEnvironment) {
        this.targetEnvironment = targetEnvironment;
    }

    public String getCostCenterCode() {
        return costCenterCode;
    }

    public void setCostCenterCode(String costCenterCode) {
        this.costCenterCode = costCenterCode;
    }

    public String getSplitAllocationsJson() {
        return splitAllocationsJson;
    }

    public void setSplitAllocationsJson(String splitAllocationsJson) {
        this.splitAllocationsJson = splitAllocationsJson;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
