package com.cloudoptima.ingestion.controller;

import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.IngestionSummaryResponse;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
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

    @GetMapping("/checkpoints")
    public ResponseEntity<List<IngestionCheckpoint>> getCheckpoints() {
        return ResponseEntity.ok(ingestionService.getAllCheckpoints());
    }

    @GetMapping("/summary")
    public ResponseEntity<IngestionSummaryResponse> getSummary() {
        return ResponseEntity.ok(ingestionService.getSummary());
    }
}
