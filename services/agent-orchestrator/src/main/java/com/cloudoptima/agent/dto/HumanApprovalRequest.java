package com.cloudoptima.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HumanApprovalRequest {
    @NotBlank
    private String approver;
    private String comment;
}
