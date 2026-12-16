package com.cloudoptima.cost.dto;

import lombok.*;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CostAllocatedEvent {
    private String eventId;
    private String resourceId;
    private String provider;
    private String team;
    private String product;
    private String environment;
    private String costCenter;
    private Double allocatedCost;
    private Double wasteScore;
    private Boolean budgetExceeded;
    private Instant allocatedAt;
}
