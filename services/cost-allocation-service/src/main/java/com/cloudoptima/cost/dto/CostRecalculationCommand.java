package com.cloudoptima.cost.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CostRecalculationCommand {
    private String commandId;
    private String team;
    private String reason;
}
