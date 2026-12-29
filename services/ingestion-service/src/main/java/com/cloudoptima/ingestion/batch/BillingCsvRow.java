package com.cloudoptima.ingestion.batch;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BillingCsvRow {
    private String externalResourceId;
    private String provider;
    private String nativeServiceType;
    private String region;
    private String accountId;
    private String owner;
    private String state;
    private String costAmount;
    private String currency;
    private String usageAmount;
    private String usageUnit;
    private String cpuPercent;
    private String memoryPercent;
    private String storageGb;
    private String networkMbps;
    private String attached;
    private String team;
    private String product;
    private String environment;
}
