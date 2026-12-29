package com.cloudoptima.ingestion.dto;

import lombok.*;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NormalizedCostEvent {
    private String eventId;
    private String externalResourceId;
    private String provider;
    private String resourceType;
    private String region;
    private String owner;
    private String teamTag;
    private String productTag;
    private String environmentTag;
    private String resourceState;
    private Double billingAmount;
    private String currency;
    private Double usageQuantity;
    private String usageUnit;
    private Double cpuUtilization;
    private Double memoryUtilization;
    private Double storageGb;
    private Double networkMbps;
    private Boolean attached;
    private String idempotencyKey;
    private Instant collectedAt;
}
