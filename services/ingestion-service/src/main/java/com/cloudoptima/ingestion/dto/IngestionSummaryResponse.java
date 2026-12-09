package com.cloudoptima.ingestion.dto;

import lombok.*;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionSummaryResponse {
    private long totalNormalizedRecords;
    private long activeCheckpoints;
    private double totalIngestedCostUsd;
    private Map<String, Long> recordsByProvider;
    private String message;
}
