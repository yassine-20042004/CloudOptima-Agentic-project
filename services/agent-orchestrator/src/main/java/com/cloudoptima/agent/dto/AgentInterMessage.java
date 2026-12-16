package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.AgentRole;
import lombok.*;
import java.time.Instant;
import java.util.Map;

/**
 * Protocole de communication inter-agents sur Kafka (Section 7.4).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AgentInterMessage {
    private String correlationId;
    private AgentRole senderAgent;
    private Instant timestamp;
    private String proposal;
    private Map<String, Object> evidence;
}
