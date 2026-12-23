package com.cloudoptima.ingestion.service;

import com.cloudoptima.ingestion.dto.IngestionStatusEvent;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.model.IngestionCollectionHistory;
import com.cloudoptima.ingestion.repository.IngestionHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionHistoryService {

    private final IngestionHistoryRepository historyRepository;
    private final IngestionKafkaProducer kafkaProducer;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IngestionCollectionHistory recordAndPublish(
            String provider,
            String accountId,
            int resourceCount,
            String status,
            String errorMessage
    ) {
        Instant now = Instant.now();
        String truncatedError = truncateError(errorMessage);

        IngestionCollectionHistory entry = IngestionCollectionHistory.builder()
                .collectedAt(now)
                .provider(provider != null ? provider : "UNKNOWN")
                .accountId(accountId)
                .resourceCount(resourceCount)
                .status(status)
                .errorMessage(truncatedError)
                .build();

        IngestionCollectionHistory saved = historyRepository.save(entry);

        IngestionStatusEvent event = IngestionStatusEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .collectedAt(now)
                .provider(saved.getProvider())
                .accountId(saved.getAccountId())
                .resourceCount(saved.getResourceCount())
                .status(saved.getStatus())
                .errorMessage(saved.getErrorMessage())
                .build();

        try {
            kafkaProducer.publishIngestionStatus(event);
        } catch (Exception ex) {
            log.warn("Kafka indisponible lors de la publication du statut d'ingestion ({}): {}",
                    saved.getProvider(), ex.getMessage());
        }

        return saved;
    }

    public List<IngestionCollectionHistory> getAllHistory() {
        return historyRepository.findAllByOrderByCollectedAtDescIdDesc();
    }

    private String truncateError(String errorMessage) {
        if (errorMessage == null || errorMessage.isBlank()) {
            return null;
        }
        return errorMessage.length() > 1000 ? errorMessage.substring(0, 1000) : errorMessage;
    }
}
