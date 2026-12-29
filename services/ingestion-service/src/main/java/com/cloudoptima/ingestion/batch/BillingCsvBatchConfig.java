package com.cloudoptima.ingestion.batch;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.service.IngestionService;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Configuration
public class BillingCsvBatchConfig {

    private static final String[] CSV_COLUMNS = {
            "externalResourceId",
            "provider",
            "nativeServiceType",
            "region",
            "accountId",
            "owner",
            "state",
            "costAmount",
            "currency",
            "usageAmount",
            "usageUnit",
            "cpuPercent",
            "memoryPercent",
            "storageGb",
            "networkMbps",
            "attached",
            "team",
            "product",
            "environment"
    };

    @Bean
    @StepScope
    public FlatFileItemReader<BillingCsvRow> billingCsvReader(
            @Value("#{jobParameters['filePath']}") String filePath,
            ResourceLoader resourceLoader
    ) {
        Resource resource = resolveResource(filePath, resourceLoader);
        return new FlatFileItemReaderBuilder<BillingCsvRow>()
                .name("billingCsvReader")
                .resource(resource)
                .linesToSkip(1)
                .delimited()
                .delimiter(",")
                .names(CSV_COLUMNS)
                .targetType(BillingCsvRow.class)
                .saveState(true)
                .build();
    }

    @Bean
    public ItemProcessor<BillingCsvRow, RawCloudBillingDto> billingCsvProcessor() {
        return row -> {
            String resourceId = requireNonBlank(row.getExternalResourceId(), "externalResourceId");
            String rawProvider = requireNonBlank(row.getProvider(), "provider");
            CloudProvider provider;
            try {
                provider = CloudProvider.valueOf(rawProvider.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(
                        "Fournisseur cloud invalide dans le CSV pour " + resourceId + " : " + rawProvider
                );
            }

            String nativeType = requireNonBlank(row.getNativeServiceType(), "nativeServiceType");
            String region = requireNonBlank(row.getRegion(), "region");
            double costAmount = parseRequiredNonNegativeDouble(row.getCostAmount(), "costAmount", resourceId);

            Map<String, String> tags = new LinkedHashMap<>();
            putIfPresent(tags, "team", row.getTeam());
            putIfPresent(tags, "product", row.getProduct());
            putIfPresent(tags, "env", row.getEnvironment());

            String accountId = trimToNull(row.getAccountId());
            String checkpointToken = accountId != null ? "csv-batch:" + accountId : "csv-batch";

            return RawCloudBillingDto.builder()
                    .externalResourceId(resourceId)
                    .provider(provider)
                    .nativeServiceType(nativeType)
                    .region(region)
                    .accountId(accountId)
                    .owner(trimToNull(row.getOwner()))
                    .state(trimToNull(row.getState()))
                    .costAmount(costAmount)
                    .currency(defaultIfBlank(row.getCurrency(), "USD"))
                    .usageAmount(parseOptionalDouble(row.getUsageAmount(), 0.0))
                    .usageUnit(defaultIfBlank(row.getUsageUnit(), "Units"))
                    .cpuPercent(parseOptionalDouble(row.getCpuPercent(), 0.0))
                    .memoryPercent(parseOptionalDouble(row.getMemoryPercent(), 0.0))
                    .storageGb(parseOptionalDouble(row.getStorageGb(), 0.0))
                    .networkMbps(parseOptionalDouble(row.getNetworkMbps(), 0.0))
                    .attached(parseOptionalBoolean(row.getAttached(), true))
                    .rawTags(tags)
                    .checkpointToken(checkpointToken)
                    .build();
        };
    }

    @Bean
    public ItemWriter<RawCloudBillingDto> billingCsvWriter(IngestionService ingestionService) {
        return chunk -> {
            for (RawCloudBillingDto dto : chunk.getItems()) {
                ingestionService.ingestSinglePayload(dto);
            }
        };
    }

    @Bean
    public Step csvBillingIngestionStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FlatFileItemReader<BillingCsvRow> billingCsvReader,
            ItemProcessor<BillingCsvRow, RawCloudBillingDto> billingCsvProcessor,
            ItemWriter<RawCloudBillingDto> billingCsvWriter,
            @Value("${cloudoptima.ingestion.batch.chunk-size:2}") int chunkSize
    ) {
        return new StepBuilder("csvBillingIngestionStep", jobRepository)
                .<BillingCsvRow, RawCloudBillingDto>chunk(Math.max(1, chunkSize), transactionManager)
                .reader(billingCsvReader)
                .processor(billingCsvProcessor)
                .writer(billingCsvWriter)
                .build();
    }

    @Bean
    public Job csvBillingIngestionJob(JobRepository jobRepository, Step csvBillingIngestionStep) {
        return new JobBuilder("csvBillingIngestionJob", jobRepository)
                .start(csvBillingIngestionStep)
                .build();
    }

    static Resource resolveResource(String filePath, ResourceLoader resourceLoader) {
        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException("Le chemin du fichier CSV est obligatoire.");
        }
        String trimmed = filePath.trim();
        if (trimmed.startsWith("classpath:") || trimmed.startsWith("file:")) {
            return resourceLoader.getResource(trimmed);
        }
        return new FileSystemResource(trimmed);
    }

    private String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Champ obligatoire manquant dans le CSV : " + fieldName);
        }
        return value.trim();
    }

    private double parseRequiredNonNegativeDouble(String value, String fieldName, String resourceId) {
        String raw = requireNonBlank(value, fieldName);
        try {
            double parsed = Double.parseDouble(raw);
            if (parsed < 0.0 || !Double.isFinite(parsed)) {
                throw new IllegalArgumentException(
                        "Coût invalide (doit être >= 0) dans le CSV pour " + resourceId + " : " + raw
                );
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "Valeur numérique invalide pour " + fieldName + " (" + resourceId + ") : " + raw
            );
        }
    }

    private double parseOptionalDouble(String value, double fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return Double.parseDouble(value.trim());
    }

    private boolean parseOptionalBoolean(String value, boolean fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private String defaultIfBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private void putIfPresent(Map<String, String> tags, String key, String value) {
        if (value != null && !value.isBlank()) {
            tags.put(key, value.trim());
        }
    }
}
