package com.cloudoptima.ingestion.dto;

import com.cloudoptima.ingestion.model.CloudProvider;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionJobCommand {
    private String jobId;
    private CloudProvider provider;
    private String accountId;
    private String requestedBy;
}
