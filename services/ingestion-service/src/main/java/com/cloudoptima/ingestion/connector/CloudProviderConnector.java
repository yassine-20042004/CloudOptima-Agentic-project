package com.cloudoptima.ingestion.connector;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import java.util.List;

/**
 * Interface d'abstraction multi-cloud pour la collecte des données de facturation et métriques (EF-ING-01, EF-ING-02).
 */
public interface CloudProviderConnector {

    CloudProvider getSupportedProvider();

    List<RawCloudBillingDto> fetchBillingAndMetrics(String accountId, String lastCheckpointToken);
}
