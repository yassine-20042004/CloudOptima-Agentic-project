package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.connector.impl.AwsBillingConnectorImpl;
import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.IngestionStatusEvent;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.messaging.impl.IngestionKafkaProducerImpl;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.IngestionCollectionHistory;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.normalizer.impl.CanonicalDataNormalizerImpl;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.IngestionHistoryRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.IngestionHistoryService;
import com.cloudoptima.ingestion.service.impl.IngestionServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class IngestionHistoryAndKafkaStatusTest {

    @Test
    void successfulCollectionRecordsSuccessHistoryAndPublishesKafkaStatus() {
        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        when(resourceRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(resourceRepository.save(any(NormalizedResourceRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        when(checkpointRepository.findByAccountId(anyString())).thenReturn(Optional.empty());
        when(checkpointRepository.save(any(IngestionCheckpoint.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionHistoryRepository historyRepository = mock(IngestionHistoryRepository.class);
        when(historyRepository.save(any(IngestionCollectionHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionKafkaProducer kafkaProducer = mock(IngestionKafkaProducer.class);
        IngestionHistoryService historyService = new IngestionHistoryService(historyRepository, kafkaProducer);

        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(new AwsBillingConnectorImpl()),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                mock(IngestionRabbitProducer.class),
                historyService
        );

        List<NormalizedResourceRecord> saved = service.triggerCollection(
                new CollectionTriggerRequest(CloudProvider.AWS, "aws-prod-101", false)
        );

        assertEquals(6, saved.size());

        ArgumentCaptor<IngestionCollectionHistory> historyCaptor = ArgumentCaptor.forClass(IngestionCollectionHistory.class);
        verify(historyRepository, times(1)).save(historyCaptor.capture());
        IngestionCollectionHistory history = historyCaptor.getValue();
        assertEquals("AWS", history.getProvider());
        assertEquals("aws-prod-101", history.getAccountId());
        assertEquals(6, history.getResourceCount());
        assertEquals("SUCCESS", history.getStatus());
        assertNull(history.getErrorMessage());
        assertNotNull(history.getCollectedAt());

        ArgumentCaptor<IngestionStatusEvent> eventCaptor = ArgumentCaptor.forClass(IngestionStatusEvent.class);
        verify(kafkaProducer, times(1)).publishIngestionStatus(eventCaptor.capture());
        IngestionStatusEvent event = eventCaptor.getValue();
        assertEquals("AWS", event.getProvider());
        assertEquals("aws-prod-101", event.getAccountId());
        assertEquals(6, event.getResourceCount());
        assertEquals("SUCCESS", event.getStatus());
        assertNull(event.getErrorMessage());
        assertNotNull(event.getEventId());
    }

    @Test
    void failedCollectionRecordsFailedHistoryAndPublishesKafkaStatusThenRethrows() {
        CloudProviderConnector failingConnector = mock(CloudProviderConnector.class);
        when(failingConnector.getSupportedProvider()).thenReturn(CloudProvider.AZURE);
        when(failingConnector.fetchBillingAndMetrics(anyString(), any()))
                .thenThrow(new IngestionException("Délai d'attente dépassé sur Azure"));

        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        when(checkpointRepository.findByAccountId(anyString())).thenReturn(Optional.empty());

        IngestionHistoryRepository historyRepository = mock(IngestionHistoryRepository.class);
        when(historyRepository.save(any(IngestionCollectionHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionKafkaProducer kafkaProducer = mock(IngestionKafkaProducer.class);
        IngestionHistoryService historyService = new IngestionHistoryService(historyRepository, kafkaProducer);

        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(failingConnector),
                new CanonicalDataNormalizerImpl(),
                mock(NormalizedResourceRepository.class),
                checkpointRepository,
                kafkaProducer,
                mock(IngestionRabbitProducer.class),
                historyService
        );

        IngestionException ex = assertThrows(IngestionException.class, () ->
                service.triggerCollection(new CollectionTriggerRequest(CloudProvider.AZURE, "az-sub-202", false))
        );
        assertTrue(ex.getMessage().contains("Azure"));

        ArgumentCaptor<IngestionCollectionHistory> historyCaptor = ArgumentCaptor.forClass(IngestionCollectionHistory.class);
        verify(historyRepository, times(1)).save(historyCaptor.capture());
        IngestionCollectionHistory history = historyCaptor.getValue();
        assertEquals("AZURE", history.getProvider());
        assertEquals("az-sub-202", history.getAccountId());
        assertEquals(0, history.getResourceCount());
        assertEquals("FAILED", history.getStatus());
        assertTrue(history.getErrorMessage().contains("Azure"));

        ArgumentCaptor<IngestionStatusEvent> eventCaptor = ArgumentCaptor.forClass(IngestionStatusEvent.class);
        verify(kafkaProducer, times(1)).publishIngestionStatus(eventCaptor.capture());
        assertEquals("FAILED", eventCaptor.getValue().getStatus());
        assertEquals(0, eventCaptor.getValue().getResourceCount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void kafkaProducerAndCollectionRemainResilientWhenKafkaIsDown() {
        // 1. KafkaTemplate throws synchronously
        KafkaTemplate<String, Object> throwingTemplate = mock(KafkaTemplate.class);
        when(throwingTemplate.send(anyString(), anyString(), any()))
                .thenThrow(new RuntimeException("Kafka broker unavailable"));

        IngestionKafkaProducerImpl producerSyncFail = new IngestionKafkaProducerImpl(throwingTemplate);
        ReflectionTestUtils.setField(producerSyncFail, "billingNormalizedTopic", "cloudoptima.billing.normalized");
        ReflectionTestUtils.setField(producerSyncFail, "ingestionStatusTopic", "cloudoptima.ingestion.status");

        IngestionStatusEvent statusEvent = IngestionStatusEvent.builder()
                .eventId("evt-1")
                .collectedAt(Instant.now())
                .provider("AWS")
                .accountId("aws-prod-101")
                .resourceCount(6)
                .status("SUCCESS")
                .build();

        assertDoesNotThrow(() -> producerSyncFail.publishIngestionStatus(statusEvent));

        // 2. KafkaTemplate returns failed CompletableFuture
        KafkaTemplate<String, Object> asyncFailTemplate = mock(KafkaTemplate.class);
        when(asyncFailTemplate.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Connection refused")));

        IngestionKafkaProducerImpl producerAsyncFail = new IngestionKafkaProducerImpl(asyncFailTemplate);
        ReflectionTestUtils.setField(producerAsyncFail, "billingNormalizedTopic", "cloudoptima.billing.normalized");
        ReflectionTestUtils.setField(producerAsyncFail, "ingestionStatusTopic", "cloudoptima.ingestion.status");

        assertDoesNotThrow(() -> producerAsyncFail.publishIngestionStatus(statusEvent));

        // 3. Full collection succeeds even when Kafka producer throws on both cost events and status events
        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        when(resourceRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(resourceRepository.save(any(NormalizedResourceRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        when(checkpointRepository.findByAccountId(anyString())).thenReturn(Optional.empty());
        when(checkpointRepository.save(any(IngestionCheckpoint.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionHistoryRepository historyRepository = mock(IngestionHistoryRepository.class);
        when(historyRepository.save(any(IngestionCollectionHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        IngestionKafkaProducer throwingProducer = mock(IngestionKafkaProducer.class);
        doThrow(new RuntimeException("Kafka status down"))
                .when(throwingProducer).publishIngestionStatus(any(IngestionStatusEvent.class));

        IngestionHistoryService historyService = new IngestionHistoryService(historyRepository, throwingProducer);
        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(new AwsBillingConnectorImpl()),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                checkpointRepository,
                throwingProducer,
                mock(IngestionRabbitProducer.class),
                historyService
        );

        List<NormalizedResourceRecord> saved = assertDoesNotThrow(() ->
                service.triggerCollection(new CollectionTriggerRequest(CloudProvider.AWS, "aws-prod-101", false))
        );
        assertEquals(6, saved.size());
        verify(historyRepository, times(1)).save(any(IngestionCollectionHistory.class));
    }
}
