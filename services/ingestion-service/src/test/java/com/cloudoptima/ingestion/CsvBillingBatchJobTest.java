package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.dto.CsvBatchJobResponse;
import com.cloudoptima.ingestion.dto.NormalizedCostEvent;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.CsvBatchJobService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:ingestion_batch_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "eureka.client.enabled=false",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.batch.job.enabled=false",
        "spring.batch.jdbc.initialize-schema=always",
        "cloudoptima.ingestion.batch.chunk-size=2"
})
class CsvBillingBatchJobTest {

    private static final String CSV_HEADER =
            "externalResourceId,provider,nativeServiceType,region,accountId,owner,state,costAmount,currency,usageAmount,usageUnit,cpuPercent,memoryPercent,storageGb,networkMbps,attached,team,product,environment\n";

    @Autowired
    private CsvBatchJobService csvBatchJobService;

    @Autowired
    private NormalizedResourceRepository resourceRepository;

    @MockBean
    private IngestionKafkaProducer kafkaProducer;

    @BeforeEach
    void setUp() {
        resourceRepository.deleteAll();
        reset(kafkaProducer);
    }

    @Test
    void shouldIngestSampleCsvFileWithoutDuplicatesWhenRunTwice() {
        CsvBatchJobResponse first = csvBatchJobService.runCsvImport(null, "sample-run-1");
        assertEquals("COMPLETED", first.getStatus());
        assertEquals(6L, first.getReadCount());
        assertEquals(6L, first.getWriteCount());

        List<NormalizedResourceRecord> afterFirst = resourceRepository.findAll();
        assertEquals(6, afterFirst.size());
        assertTrue(afterFirst.stream().anyMatch(r -> "i-csv-aws-vm-01".equals(r.getExternalResourceId())
                && Double.valueOf(210.5).equals(r.getNetworkMbps())));
        assertTrue(afterFirst.stream().anyMatch(r -> "vol-csv-aws-disk-03".equals(r.getExternalResourceId())
                && Double.valueOf(0.0).equals(r.getNetworkMbps())
                && Boolean.FALSE.equals(r.getAttached())));

        verify(kafkaProducer, times(6)).publishNormalizedCostEvent(any());
        verify(kafkaProducer, never()).publishUpdatedCostEvent(any());

        // Re-running with same sample CSV and a new jobKey must NOT duplicate records or publish Kafka updates
        CsvBatchJobResponse second = csvBatchJobService.runCsvImport(null, "sample-run-2");
        assertEquals("COMPLETED", second.getStatus());
        assertEquals(6L, second.getWriteCount());
        assertEquals(6, resourceRepository.count());

        verify(kafkaProducer, times(6)).publishNormalizedCostEvent(any());
        verify(kafkaProducer, never()).publishUpdatedCostEvent(any());
    }

    @Test
    void shouldResumeFromLastCommittedChunkAfterFailureWithoutDuplicates(@TempDir Path tempDir) throws IOException {
        Path csvFile = tempDir.resolve("resume-billing.csv");
        String badCsv = CSV_HEADER
                + "i-res-01,AWS,AmazonEC2:m5.large,eu-west-3,acc-1,sre,running,100.00,USD,700,Hours,30,40,100,120.0,true,core,api,prod\n"
                + "i-res-02,AWS,AmazonEC2:m5.large,eu-west-3,acc-1,sre,running,150.00,USD,710,Hours,45,55,120,180.0,true,core,api,prod\n"
                + "i-res-03,AZURE,Microsoft.Compute/virtualMachines:Standard_D4s_v3,westeurope,acc-2,ops,running,-25.00,USD,500,Hours,20,30,128,90.0,true,data,etl,staging\n"
                + "i-res-04,AZURE,Microsoft.Sql/servers/databases:GP_Gen5_4,francecentral,acc-2,dba,online,420.00,USD,720,Hours,40,65,512,160.0,true,erp,sql,prod\n";
        Files.writeString(csvFile, badCsv, StandardCharsets.UTF_8);

        // Attempt 1 fails on row 3 (chunk 2) -> chunk 1 (rows 1 & 2) is committed, chunk 2 rolls back
        CsvBatchJobResponse attempt1 = csvBatchJobService.runCsvImport(csvFile.toString(), "resume-test-1");
        assertEquals("FAILED", attempt1.getStatus());
        assertEquals(4L, attempt1.getReadCount(), "Chunk 1 (2 rows) + failed chunk 2 (2 rows) were read");
        assertEquals(2L, attempt1.getWriteCount(), "Only chunk 1 (2 rows) was committed");
        assertEquals(2, resourceRepository.count());

        // Fix row 3 and resume the SAME jobKey
        String fixedCsv = badCsv.replace("-25.00", "199.00");
        Files.writeString(csvFile, fixedCsv, StandardCharsets.UTF_8);

        CsvBatchJobResponse attempt2 = csvBatchJobService.runCsvImport(csvFile.toString(), "resume-test-1");
        assertEquals("COMPLETED", attempt2.getStatus());
        assertEquals(2L, attempt2.getReadCount(), "Restart must resume after chunk 1 without re-reading rows 1-2");
        assertEquals(2L, attempt2.getWriteCount(), "Restart must only write the remaining 2 rows");
        assertEquals(4, resourceRepository.count(), "All 4 rows must be present with zero duplicates");

        // Re-running a completed jobKey must be rejected cleanly
        IngestionException ex = assertThrows(IngestionException.class,
                () -> csvBatchJobService.runCsvImport(csvFile.toString(), "resume-test-1"));
        assertTrue(ex.getMessage().contains("déjà été traité"));
    }

    @Test
    void shouldPublishUpdatedEventWhenCsvReimportChangesCost(@TempDir Path tempDir) throws IOException {
        Path csvFile = tempDir.resolve("cost-update.csv");
        String initialCsv = CSV_HEADER
                + "i-upd-csv-01,AWS,AmazonEC2:c6i.xlarge,eu-west-3,acc-1,sre,running,120.00,USD,500,Hours,35,50,160,220.0,true,core,api,prod\n";
        Files.writeString(csvFile, initialCsv, StandardCharsets.UTF_8);

        CsvBatchJobResponse first = csvBatchJobService.runCsvImport(csvFile.toString(), "cost-upd-1");
        assertEquals("COMPLETED", first.getStatus());
        assertEquals(1, resourceRepository.count());
        String initialKey = resourceRepository.findAll().get(0).getIdempotencyKey();

        String updatedCsv = initialCsv.replace("120.00", "210.00");
        Files.writeString(csvFile, updatedCsv, StandardCharsets.UTF_8);

        CsvBatchJobResponse second = csvBatchJobService.runCsvImport(csvFile.toString(), "cost-upd-2");
        assertEquals("COMPLETED", second.getStatus());
        assertEquals(1, resourceRepository.count());
        assertEquals(210.0, resourceRepository.findAll().get(0).getBillingAmount());

        verify(kafkaProducer, times(1)).publishNormalizedCostEvent(any());
        ArgumentCaptor<NormalizedCostEvent> captor = ArgumentCaptor.forClass(NormalizedCostEvent.class);
        verify(kafkaProducer, times(1)).publishUpdatedCostEvent(captor.capture());
        assertEquals(initialKey, captor.getValue().getIdempotencyKey());
        assertEquals(210.0, captor.getValue().getBillingAmount());
    }
}
