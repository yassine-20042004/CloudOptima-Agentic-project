package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.ExecutionMode;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AgentProposalRequest {
    @NotBlank
    private String resourceId;
    @NotBlank
    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    @NotBlank
    private String recommendedAction;
    private Double actualCost;
    private Double estimatedMonthlySavings;
    private String anomalyType;
    private ExecutionMode executionMode;
}
