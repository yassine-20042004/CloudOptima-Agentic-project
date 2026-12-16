package com.cloudoptima.cost.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Canonical cloud cost record received for allocation and compliance evaluation (Section 8.1).
 */
@Entity
@Table(
        name = "cloud_cost_records",
        indexes = {
                @Index(name = "idx_cost_records_provider_period", columnList = "provider, periodStart, periodEnd"),
                @Index(name = "idx_cost_records_compliance", columnList = "complianceStatus")
        }
)
public class CloudCostRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(nullable = false, length = 180)
    private String externalResourceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CloudProviderType provider;

    @Column(nullable = false, length = 80)
    private String resourceType;

    @Column(nullable = false, length = 64)
    private String region;

    @Column(length = 120)
    private String owner;

    @Column(nullable = false)
    private Instant periodStart;

    @Column(nullable = false)
    private Instant periodEnd;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 8)
    private String currency = "USD";

    @Column(nullable = false, length = 80)
    private String billingCategory;

    @Column(length = 40)
    private String usageUnit;

    @Column(precision = 19, scale = 4)
    private BigDecimal usageQuantity;

    @Column(length = 4000)
    private String rawTagsJson;

    @Column(length = 80)
    private String resolvedTeam;

    @Column(length = 80)
    private String resolvedProduct;

    @Column(length = 40)
    private String resolvedEnvironment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TagComplianceStatus complianceStatus;

    @Column(nullable = false, updatable = false)
    private Instant ingestedAt;

    @PrePersist
    void onCreate() {
        if (ingestedAt == null) {
            ingestedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getExternalResourceId() {
        return externalResourceId;
    }

    public void setExternalResourceId(String externalResourceId) {
        this.externalResourceId = externalResourceId;
    }

    public CloudProviderType getProvider() {
        return provider;
    }

    public void setProvider(CloudProviderType provider) {
        this.provider = provider;
    }

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public Instant getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(Instant periodStart) {
        this.periodStart = periodStart;
    }

    public Instant getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(Instant periodEnd) {
        this.periodEnd = periodEnd;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getBillingCategory() {
        return billingCategory;
    }

    public void setBillingCategory(String billingCategory) {
        this.billingCategory = billingCategory;
    }

    public String getUsageUnit() {
        return usageUnit;
    }

    public void setUsageUnit(String usageUnit) {
        this.usageUnit = usageUnit;
    }

    public BigDecimal getUsageQuantity() {
        return usageQuantity;
    }

    public void setUsageQuantity(BigDecimal usageQuantity) {
        this.usageQuantity = usageQuantity;
    }

    public String getRawTagsJson() {
        return rawTagsJson;
    }

    public void setRawTagsJson(String rawTagsJson) {
        this.rawTagsJson = rawTagsJson;
    }

    public String getResolvedTeam() {
        return resolvedTeam;
    }

    public void setResolvedTeam(String resolvedTeam) {
        this.resolvedTeam = resolvedTeam;
    }

    public String getResolvedProduct() {
        return resolvedProduct;
    }

    public void setResolvedProduct(String resolvedProduct) {
        this.resolvedProduct = resolvedProduct;
    }

    public String getResolvedEnvironment() {
        return resolvedEnvironment;
    }

    public void setResolvedEnvironment(String resolvedEnvironment) {
        this.resolvedEnvironment = resolvedEnvironment;
    }

    public TagComplianceStatus getComplianceStatus() {
        return complianceStatus;
    }

    public void setComplianceStatus(TagComplianceStatus complianceStatus) {
        this.complianceStatus = complianceStatus;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }

    public void setIngestedAt(Instant ingestedAt) {
        this.ingestedAt = ingestedAt;
    }
}
