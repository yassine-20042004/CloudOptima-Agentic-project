package com.cloudoptima.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutoCollectConfigDto {
    private Boolean enabled;
    private Integer intervalMinutes;
    private String awsAccountId;
    private String azureAccountId;
    private Instant lastAutoCollectAt;
    private Instant nextScheduledAt;
}
