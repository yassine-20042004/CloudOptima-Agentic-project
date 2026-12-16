package com.cloudoptima.analytics.dto;

import lombok.*;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ForecastBatchCommand {
    private String batchId;
    private String team;
    private List<Double> historicalDailyCosts;
}
