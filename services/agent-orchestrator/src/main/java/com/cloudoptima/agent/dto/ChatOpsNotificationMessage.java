package com.cloudoptima.agent.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatOpsNotificationMessage {
    private String correlationId;
    private String channel;
    private String team;
    private String resourceId;
    private String proposedAction;
    private Double estimatedMonthlySavings;
    private String status;
    private String message;
}
