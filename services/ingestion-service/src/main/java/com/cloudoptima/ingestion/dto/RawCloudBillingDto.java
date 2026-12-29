package com.cloudoptima.ingestion.dto;

import com.cloudoptima.ingestion.model.CloudProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RawCloudBillingDto {
    @NotBlank
    private String externalResourceId;
    @NotNull
    private CloudProvider provider;
    @NotBlank
    private String nativeServiceType;
    @NotBlank
    private String region;
    private String accountId;
    private String owner;
    private String state;
    @NotNull
    private Double costAmount;
    private String currency;
    private Double usageAmount;
    private String usageUnit;
    private Double cpuPercent;
    private Double memoryPercent;
    private Double storageGb;
    private Double networkMbps;
    private Boolean attached;
    private Map<String, String> rawTags;
    private String checkpointToken;
}
