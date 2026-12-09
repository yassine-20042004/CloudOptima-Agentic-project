package com.cloudoptima.cost.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaggingRuleRequest {
    @NotBlank
    private String ruleName;
    @NotBlank
    private String resourcePattern;
    @NotBlank
    private String targetTeam;
    @NotBlank
    private String targetProduct;
    @NotBlank
    private String targetCostCenter;
    private String targetEnvironment;
    private Integer priority;
}
