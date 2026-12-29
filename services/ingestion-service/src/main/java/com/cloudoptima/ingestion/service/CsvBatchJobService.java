package com.cloudoptima.ingestion.service;

import com.cloudoptima.ingestion.dto.CsvBatchJobResponse;
import com.cloudoptima.ingestion.exception.IngestionException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CsvBatchJobService {

    private final JobLauncher jobLauncher;
    private final Job csvBillingIngestionJob;
    private final ResourceLoader resourceLoader;
    private final IngestionHistoryService historyService;

    @Value("${cloudoptima.ingestion.batch.default-csv-path:classpath:sample/cloud-billing-sample.csv}")
    private String defaultCsvPath;

    public CsvBatchJobResponse runCsvImport(String filePath, String jobKey) {
        String resolvedPath = (filePath == null || filePath.isBlank()) ? defaultCsvPath : filePath.trim();
        String resolvedJobKey = (jobKey == null || jobKey.isBlank()) ? UUID.randomUUID().toString() : jobKey.trim();

        Resource resource = (resolvedPath.startsWith("classpath:") || resolvedPath.startsWith("file:"))
                ? resourceLoader.getResource(resolvedPath)
                : new FileSystemResource(resolvedPath);
        if (!resource.exists()) {
            throw new IngestionException("Fichier CSV introuvable : " + resolvedPath);
        }

        JobParameters parameters = new JobParametersBuilder()
                .addString("filePath", resolvedPath)
                .addString("jobKey", resolvedJobKey)
                .toJobParameters();

        try {
            JobExecution execution = jobLauncher.run(csvBillingIngestionJob, parameters);
            long readCount = execution.getStepExecutions().stream()
                    .mapToLong(StepExecution::getReadCount)
                    .sum();
            long writeCount = execution.getStepExecutions().stream()
                    .mapToLong(StepExecution::getWriteCount)
                    .sum();
            String status = execution.getStatus().name();
            String exitDescription = execution.getExitStatus().getExitDescription();
            String errorMessage = "FAILED".equals(status)
                    ? (exitDescription != null && !exitDescription.isBlank() ? exitDescription : "Échec du lot CSV.")
                    : null;

            recordHistorySafely(resolvedJobKey, (int) writeCount, "COMPLETED".equals(status) ? "SUCCESS" : status, errorMessage);

            return CsvBatchJobResponse.builder()
                    .jobExecutionId(execution.getId())
                    .jobKey(resolvedJobKey)
                    .filePath(resolvedPath)
                    .status(status)
                    .readCount(readCount)
                    .writeCount(writeCount)
                    .exitDescription(exitDescription)
                    .build();
        } catch (JobInstanceAlreadyCompleteException ex) {
            throw new IngestionException("Ce lot CSV a déjà été traité avec succès (jobKey=" + resolvedJobKey + ").");
        } catch (JobExecutionAlreadyRunningException ex) {
            throw new IngestionException("Ce lot CSV est déjà en cours d'exécution (jobKey=" + resolvedJobKey + ").");
        } catch (JobRestartException | JobParametersInvalidException ex) {
            throw new IngestionException("Impossible de lancer ou reprendre le lot CSV : " + ex.getMessage());
        }
    }

    private void recordHistorySafely(String jobKey, int writeCount, String status, String errorMessage) {
        try {
            historyService.recordAndPublish("CSV_BATCH", jobKey, writeCount, status, errorMessage);
        } catch (Exception ex) {
            log.warn("Impossible d'enregistrer l'historique du lot CSV [{}]: {}", jobKey, ex.getMessage());
        }
    }
}
