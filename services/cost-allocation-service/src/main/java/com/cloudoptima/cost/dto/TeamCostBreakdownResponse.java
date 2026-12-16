package com.cloudoptima.cost.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamCostBreakdownResponse {
    private String team;
    private long resourceCount;
    private double totalAllocatedCost;
    private double averageWasteScore;
    private double monthlyBudget;
    private double budgetUtilizationPercent;
}
