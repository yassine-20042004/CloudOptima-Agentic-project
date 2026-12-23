package com.cloudoptima.ingestion.service;

import com.cloudoptima.ingestion.dto.AutoCollectConfigDto;
import com.cloudoptima.ingestion.dto.CollectionTriggerRequest;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.model.CloudProvider;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ScheduledFuture;

@Slf4j
@Service
public class AutoCollectionSchedulerService implements DisposableBean {

    private static final int MIN_INTERVAL_MINUTES = 1;

    private final IngestionService ingestionService;
    private final ThreadPoolTaskScheduler taskScheduler;

    private boolean enabled;
    private int intervalMinutes;
    private String awsAccountId;
    private String azureAccountId;
    private Instant lastAutoCollectAt;
    private Instant nextScheduledAt;
    private ScheduledFuture<?> scheduledFuture;

    public AutoCollectionSchedulerService(
            IngestionService ingestionService,
            @Value("${cloudoptima.ingestion.auto-collect.enabled:false}") boolean enabled,
            @Value("${cloudoptima.ingestion.auto-collect.interval-minutes:5}") int intervalMinutes,
            @Value("${cloudoptima.ingestion.auto-collect.aws-account-id:aws-prod-101}") String awsAccountId,
            @Value("${cloudoptima.ingestion.auto-collect.azure-account-id:az-sub-202}") String azureAccountId
    ) {
        this.ingestionService = ingestionService;
        this.enabled = enabled;
        this.intervalMinutes = Math.max(MIN_INTERVAL_MINUTES, intervalMinutes);
        this.awsAccountId = (awsAccountId == null || awsAccountId.isBlank()) ? "aws-prod-101" : awsAccountId.trim();
        this.azureAccountId = (azureAccountId == null || azureAccountId.isBlank()) ? "az-sub-202" : azureAccountId.trim();

        this.taskScheduler = new ThreadPoolTaskScheduler();
        this.taskScheduler.setPoolSize(1);
        this.taskScheduler.setThreadNamePrefix("ingestion-auto-collect-");
        this.taskScheduler.setDaemon(true);
        this.taskScheduler.initialize();
    }

    @PostConstruct
    public synchronized void initSchedule() {
        rescheduleInternal();
    }

    public synchronized AutoCollectConfigDto getConfig() {
        return AutoCollectConfigDto.builder()
                .enabled(enabled)
                .intervalMinutes(intervalMinutes)
                .awsAccountId(awsAccountId)
                .azureAccountId(azureAccountId)
                .lastAutoCollectAt(lastAutoCollectAt)
                .nextScheduledAt(nextScheduledAt)
                .build();
    }

    public synchronized AutoCollectConfigDto updateConfig(AutoCollectConfigDto request) {
        if (request == null) {
            throw new IngestionException("La configuration de collecte automatique est requise.");
        }
        if (request.getIntervalMinutes() != null) {
            if (request.getIntervalMinutes() < MIN_INTERVAL_MINUTES) {
                throw new IngestionException("L'intervalle de collecte automatique doit être d'au moins 1 minute.");
            }
            this.intervalMinutes = request.getIntervalMinutes();
        }
        if (request.getEnabled() != null) {
            this.enabled = request.getEnabled();
        }
        if (request.getAwsAccountId() != null && !request.getAwsAccountId().isBlank()) {
            this.awsAccountId = request.getAwsAccountId().trim();
        }
        if (request.getAzureAccountId() != null && !request.getAzureAccountId().isBlank()) {
            this.azureAccountId = request.getAzureAccountId().trim();
        }

        rescheduleInternal();
        return getConfig();
    }

    private void rescheduleInternal() {
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
            scheduledFuture = null;
        }
        if (!enabled) {
            nextScheduledAt = null;
            log.info("Collecte automatique désactivée.");
            return;
        }

        Duration period = Duration.ofMinutes(intervalMinutes);
        Instant firstRun = Instant.now().plus(period);
        nextScheduledAt = firstRun;
        scheduledFuture = taskScheduler.scheduleAtFixedRate(this::runAutoCollectionCycle, firstRun, period);
        log.info("Collecte automatique activée toutes les {} minute(s) (prochaine exécution : {}).",
                intervalMinutes, firstRun);
    }

    public void runAutoCollectionCycle() {
        log.info("Exécution de la collecte automatique (AWS: {}, Azure: {})...", awsAccountId, azureAccountId);
        try {
            ingestionService.triggerCollection(new CollectionTriggerRequest(CloudProvider.AWS, awsAccountId, false));
            ingestionService.triggerCollection(new CollectionTriggerRequest(CloudProvider.AZURE, azureAccountId, false));
            synchronized (this) {
                lastAutoCollectAt = Instant.now();
                if (enabled) {
                    nextScheduledAt = lastAutoCollectAt.plus(Duration.ofMinutes(intervalMinutes));
                }
            }
        } catch (Exception ex) {
            log.error("Erreur lors du cycle de collecte automatique : {}", ex.getMessage(), ex);
        }
    }

    @Override
    public void destroy() {
        if (scheduledFuture != null) {
            scheduledFuture.cancel(false);
        }
        taskScheduler.shutdown();
    }
}
