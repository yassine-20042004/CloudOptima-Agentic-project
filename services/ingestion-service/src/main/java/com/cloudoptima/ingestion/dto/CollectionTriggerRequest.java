package com.cloudoptima.ingestion.dto;

import com.cloudoptima.ingestion.model.CloudProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CollectionTriggerRequest {
    @NotNull
    private CloudProvider provider;
    @NotBlank
    private String accountId;
    private boolean asyncViaRabbitMq;
}
