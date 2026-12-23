package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.connector.impl.AwsBillingConnectorImpl;
import com.cloudoptima.ingestion.connector.impl.AzureBillingConnectorImpl;
import com.cloudoptima.ingestion.dto.AutoCollectConfigDto;
import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.normalizer.impl.CanonicalDataNormalizerImpl;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.AutoCollectionSchedulerService;
import com.cloudoptima.ingestion.service.IngestionHistoryService;
import com.cloudoptima.ingestion.service.IngestionService;
import com.cloudoptima.ingestion.service.impl.IngestionServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class IngestionAutoCollectAndRestartTest {

    @Test
    void resourceProfilesRemainStableAcrossRepeatedCollections() {
        AwsBillingConnectorImpl aws = new AwsBillingConnectorImpl();
        AzureBillingConnectorImpl azure = new AzureBillingConnectorImpl();

        for (int i = 0; i < 25; i++) {
            Map<String, RawCloudBillingDto> awsById = new LinkedHashMap<>();
            for (RawCloudBillingDto dto : aws.fetchBillingAndMetrics("aws-prod-101", null)) {
                awsById.put(dto.getExternalResourceId(), dto);
            }

            // Serveurs peu utilisés restent toujours sous 10 % CPU
            assertTrue(awsById.get("i-0a91f8c2e31b40123").getCpuPercent() < 10.0);
            assertTrue(awsById.get("i-0gpu9918aa3300112").getCpuPercent() < 10.0);

            // Disque non attaché reste non attaché et à 0 % CPU
            assertFalse(awsById.get("vol-08812bc91a7745001").getAttached());
            assertEquals(0.0, awsById.get("vol-08812bc91a7745001").getCpuPercent());

            // Serveurs actifs restent au-dessus de 10 % CPU et attachés
            assertTrue(awsById.get("i-0c44d1a9f72e81204").getCpuPercent() >= 10.0);
            assertTrue(awsById.get("db-0912prod-orders-01").getCpuPercent() >= 10.0);
            assertTrue(awsById.get("eks-node-07b3c12f").getCpuPercent() >= 10.0);

            Map<String, RawCloudBillingDto> azById = new LinkedHashMap<>();
            for (RawCloudBillingDto dto : azure.fetchBillingAndMetrics("az-sub-202", null)) {
                String shortName = dto.getExternalResourceId()
                        .substring(dto.getExternalResourceId().lastIndexOf('/') + 1);
                azById.put(shortName, dto);
            }

            // VM désallouée (inactive) reste désallouée avec CPU=0, RAM=0, usage=0
            RawCloudBillingDto deallocatedVm = azById.get("vm-legacy-01");
            assertEquals("deallocated", deallocatedVm.getState());
            assertEquals(0.0, deallocatedVm.getCpuPercent());
            assertEquals(0.0, deallocatedVm.getMemoryPercent());
            assertEquals(0.0, deallocatedVm.getUsageAmount());

            // Ressources non attachées restent non attachées
            assertFalse(azById.get("disk-archive-04").getAttached());
            assertFalse(azById.get("pip-orphan-07").getAttached());

            // Ressources actives restent actives (CPU >= 10 %)
            assertTrue(azById.get("vm-gpu-nc6-01").getCpuPercent() >= 10.0);
            assertTrue(azById.get("sql-finance-01").getCpuPercent() >= 10.0);
            assertTrue(azById.get("aks-prod-01").getCpuPercent() >= 10.0);
        }
    }

    @Test
    void autoCollectionEnforcesMinimumOneMinuteAndCanBeToggledAndExecuted() {
        IngestionService ingestionService = mock(IngestionService.class);
        AutoCollectionSchedulerService scheduler = new AutoCollectionSchedulerService(
                ingestionService, false, 5, "aws-prod-101", "az-sub-202"
        );
        try {
            scheduler.initSchedule();
            assertFalse(scheduler.getConfig().getEnabled());
            assertNull(scheduler.getConfig().getNextScheduledAt());

            // Intervalle < 1 minute rejeté
            assertThrows(IngestionException.class, () ->
                    scheduler.updateConfig(AutoCollectConfigDto.builder().enabled(true).intervalMinutes(0).build())
            );
            assertThrows(IngestionException.class, () ->
                    scheduler.updateConfig(AutoCollectConfigDto.builder().enabled(true).intervalMinutes(-2).build())
            );

            // Activation à 1 minute
            AutoCollectConfigDto enabledCfg = scheduler.updateConfig(
                    AutoCollectConfigDto.builder().enabled(true).intervalMinutes(1).build()
            );
            assertTrue(enabledCfg.getEnabled());
            assertEquals(1, enabledCfg.getIntervalMinutes());
            assertNotNull(enabledCfg.getNextScheduledAt());

            // Exécution d'un cycle automatique
            scheduler.runAutoCollectionCycle();
            verify(ingestionService, times(1)).triggerCollection(
                    new CollectionTriggerRequest(CloudProvider.AWS, "aws-prod-101", false)
            );
            verify(ingestionService, times(1)).triggerCollection(
                    new CollectionTriggerRequest(CloudProvider.AZURE, "az-sub-202", false)
            );
            assertNotNull(scheduler.getConfig().getLastAutoCollectAt());

            // Désactivation
            AutoCollectConfigDto disabledCfg = scheduler.updateConfig(
                    AutoCollectConfigDto.builder().enabled(false).build()
            );
            assertFalse(disabledCfg.getEnabled());
            assertNull(disabledCfg.getNextScheduledAt());
        } finally {
            scheduler.destroy();
        }
    }

    @Test
    void existingCheckpointAndMonthlyRecordsProduceZeroDuplicatesAfterRestart() {
        Map<String, NormalizedResourceRecord> recordStore = new LinkedHashMap<>();
        Map<String, IngestionCheckpoint> checkpointStore = new LinkedHashMap<>();

        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.existsByIdempotencyKey(anyString()))
                .thenAnswer(inv -> recordStore.containsKey(inv.getArgument(0)));
        when(resourceRepository.findByIdempotencyKey(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(recordStore.get(inv.getArgument(0))));
        when(resourceRepository.save(any(NormalizedResourceRecord.class)))
                .thenAnswer(inv -> {
                    NormalizedResourceRecord r = inv.getArgument(0);
                    if (r.getId() == null) {
                        r.setId((long) (recordStore.size() + 1));
                    }
                    recordStore.put(r.getIdempotencyKey(), r);
                    return r;
                });
        when(resourceRepository.findAll()).thenAnswer(inv -> new ArrayList<>(recordStore.values()));

        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        when(checkpointRepository.findByAccountId(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(checkpointStore.get(inv.getArgument(0))));
        when(checkpointRepository.save(any(IngestionCheckpoint.class)))
                .thenAnswer(inv -> {
                    IngestionCheckpoint cp = inv.getArgument(0);
                    if (cp.getId() == null) {
                        cp.setId((long) (checkpointStore.size() + 1));
                    }
                    checkpointStore.put(cp.getAccountId(), cp);
                    return cp;
                });

        IngestionKafkaProducer kafkaProducer = mock(IngestionKafkaProducer.class);
        IngestionRabbitProducer rabbitProducer = mock(IngestionRabbitProducer.class);
        IngestionHistoryService historyService = mock(IngestionHistoryService.class);

        // Instance 1 (avant redémarrage)
        IngestionServiceImpl beforeRestart = new IngestionServiceImpl(
                List.of(new AwsBillingConnectorImpl(), new AzureBillingConnectorImpl()),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                rabbitProducer,
                historyService
        );

        beforeRestart.triggerCollection(new CollectionTriggerRequest(CloudProvider.AWS, "aws-prod-101", false));
        assertEquals(1, checkpointStore.size());
        assertEquals(6, recordStore.size());
        String firstToken = checkpointStore.get("aws-prod-101").getLastCheckpointToken();
        Long checkpointId = checkpointStore.get("aws-prod-101").getId();
        assertEquals(6L, checkpointStore.get("aws-prod-101").getTotalRecordsIngested());

        // Instance 2 (simulation d'un redémarrage du service avec la même base PostgreSQL)
        IngestionServiceImpl afterRestart = new IngestionServiceImpl(
                List.of(new AwsBillingConnectorImpl(), new AzureBillingConnectorImpl()),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                rabbitProducer,
                historyService
        );

        afterRestart.triggerCollection(new CollectionTriggerRequest(CloudProvider.AWS, "  aws-prod-101  ", false));

        assertEquals(1, checkpointStore.size(), "Aucun doublon de checkpoint après redémarrage");
        assertEquals(checkpointId, checkpointStore.get("aws-prod-101").getId());
        assertEquals(6, recordStore.size(), "Aucun doublon de ressource après redémarrage");
        assertEquals(6L, checkpointStore.get("aws-prod-101").getTotalRecordsIngested(),
                "Le compteur du checkpoint ne doit pas gonfler sur des mises à jour");
        assertNotNull(checkpointStore.get("aws-prod-101").getLastCheckpointToken());
        verify(kafkaProducer, times(6)).publishNormalizedCostEvent(any());
        assertNotNull(firstToken);
    }
}
