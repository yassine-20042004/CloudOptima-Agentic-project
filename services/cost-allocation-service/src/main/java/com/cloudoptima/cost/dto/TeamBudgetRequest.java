package com.cloudoptima.cost.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamBudgetRequest {
    @NotBlank
    private String team;
    @NotNull
    private Double monthlyBudget;
    private String currency;
    private Double alertThresholdPercent;
}
