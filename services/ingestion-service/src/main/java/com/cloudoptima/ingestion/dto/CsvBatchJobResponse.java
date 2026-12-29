package com.cloudoptima.ingestion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvBatchJobResponse {
    private Long jobExecutionId;
    private String jobKey;
    private String filePath;
    private String status;
    private long readCount;
    private long writeCount;
    private String exitDescription;
}
