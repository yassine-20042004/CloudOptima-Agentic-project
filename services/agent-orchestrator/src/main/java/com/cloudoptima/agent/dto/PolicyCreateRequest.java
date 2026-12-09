package com.cloudoptima.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PolicyCreateRequest {
    @NotBlank
    private String policyName;
    @NotBlank
    private String yamlRule;
    private String scopeTeam;
    private String scopeEnvironment;
    private Double maxBlastRadius;
    private Boolean requireHumanApproval;
    private Boolean autoSnapshotEnabled;
}
