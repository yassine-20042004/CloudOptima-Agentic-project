package com.cloudoptima.ingestion.dto;

import lombok.*;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionStatusEvent {
    private String eventId;
    private Instant collectedAt;
    private String provider;
    private String accountId;
    private int resourceCount;
    private String status;
    private String errorMessage;
}
