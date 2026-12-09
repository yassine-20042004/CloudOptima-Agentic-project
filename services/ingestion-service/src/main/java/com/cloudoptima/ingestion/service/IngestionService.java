package com.cloudoptima.ingestion.service;

import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.IngestionSummaryResponse;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;

import java.util.List;

/**
 * Interface principale du microservice d'ingestion et normalisation (EF-ING).
 */
public interface IngestionService {

    List<NormalizedResourceRecord> triggerCollection(CollectionTriggerRequest request);

    NormalizedResourceRecord ingestSinglePayload(RawCloudBillingDto rawDto);

    List<NormalizedResourceRecord> getAllNormalizedRecords();

    List<IngestionCheckpoint> getAllCheckpoints();

    IngestionSummaryResponse getSummary();
}
