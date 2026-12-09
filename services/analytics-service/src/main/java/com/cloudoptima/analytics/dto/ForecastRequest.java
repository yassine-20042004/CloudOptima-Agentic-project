package com.cloudoptima.analytics.dto;

import lombok.*;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ForecastRequest {
    private List<Double> historicalDailyCosts;
}
