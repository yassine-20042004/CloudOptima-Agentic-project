package com.cloudoptima.analytics.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamWasteScoreDto {
    private String team;
    private Integer resourceCount;
    private Integer orphanCount;
    private Double averageWasteScore;
    private Double maxWasteScore;
    private Double totalBillingAmount;
    private Double totalEstimatedMonthlyWaste;
    private Double wastePercentage;
    private String wasteLevel;
}
