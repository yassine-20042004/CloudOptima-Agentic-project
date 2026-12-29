package com.cloudoptima.ingestion.controller;

import com.cloudoptima.ingestion.dto.AutoCollectConfigDto;
import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.CsvBatchJobResponse;
import com.cloudoptima.ingestion.dto.CsvBatchTriggerRequest;
import com.cloudoptima.ingestion.dto.IngestionSummaryResponse;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.IngestionCollectionHistory;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.service.AutoCollectionSchedulerService;
import com.cloudoptima.ingestion.service.CsvBatchJobService;
import com.cloudoptima.ingestion.service.IngestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ingestion")
@RequiredArgsConstructor
public class IngestionController {

    private final IngestionService ingestionService;
    private final AutoCollectionSchedulerService autoCollectionSchedulerService;
    private final CsvBatchJobService csvBatchJobService;

    @PostMapping("/collect")
    public ResponseEntity<Map<String, Object>> triggerCollection(@Valid @RequestBody CollectionTriggerRequest request) {
        List<NormalizedResourceRecord> records = ingestionService.triggerCollection(request);
        if (request.isAsyncViaRabbitMq()) {
            return ResponseEntity.accepted().body(Map.of(
                    "status", "QUEUED_IN_RABBITMQ",
                    "provider", request.getProvider().name(),
                    "accountId", request.getAccountId()
            ));
        }
        return ResponseEntity.ok(Map.of(
                "status", "INGESTED",
                "count", records.size(),
                "records", records
        ));
    }

    @PostMapping("/collect/raw")
    public ResponseEntity<NormalizedResourceRecord> ingestRaw(@Valid @RequestBody RawCloudBillingDto rawDto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ingestionService.ingestSinglePayload(rawDto));
    }

    @GetMapping("/records")
    public ResponseEntity<List<NormalizedResourceRecord>> getRecords() {
        return ResponseEntity.ok(ingestionService.getAllNormalizedRecords());
    }

    @GetMapping("/records/current-month")
    public ResponseEntity<List<NormalizedResourceRecord>> getCurrentMonthRecords() {
        return ResponseEntity.ok(ingestionService.getCurrentMonthRecords());
    }

    @GetMapping("/records/{id}")
    public ResponseEntity<NormalizedResourceRecord> getRecordById(@PathVariable Long id) {
        return ResponseEntity.ok(ingestionService.getRecordById(id));
    }

    @GetMapping("/checkpoints")
    public ResponseEntity<List<IngestionCheckpoint>> getCheckpoints() {
        return ResponseEntity.ok(ingestionService.getAllCheckpoints());
    }

    @GetMapping("/history")
    public ResponseEntity<List<IngestionCollectionHistory>> getHistory() {
        return ResponseEntity.ok(ingestionService.getCollectionHistory());
    }

    @GetMapping("/summary")
    public ResponseEntity<IngestionSummaryResponse> getSummary() {
        return ResponseEntity.ok(ingestionService.getSummary());
    }

    @GetMapping("/auto-collect")
    public ResponseEntity<AutoCollectConfigDto> getAutoCollectConfig() {
        return ResponseEntity.ok(autoCollectionSchedulerService.getConfig());
    }

    @PutMapping("/auto-collect")
    public ResponseEntity<AutoCollectConfigDto> updateAutoCollectConfig(@RequestBody AutoCollectConfigDto request) {
        return ResponseEntity.ok(autoCollectionSchedulerService.updateConfig(request));
    }

    @PostMapping("/batch/csv")
    public ResponseEntity<CsvBatchJobResponse> runCsvBatch(@RequestBody(required = false) CsvBatchTriggerRequest request) {
        String filePath = request != null ? request.getFilePath() : null;
        String jobKey = request != null ? request.getJobKey() : null;
        return ResponseEntity.ok(csvBatchJobService.runCsvImport(filePath, jobKey));
    }
}
