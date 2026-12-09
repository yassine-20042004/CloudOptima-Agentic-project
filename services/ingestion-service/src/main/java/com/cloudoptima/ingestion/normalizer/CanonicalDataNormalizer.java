package com.cloudoptima.ingestion.normalizer;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;

/**
 * Interface de normalisation canonique et d'enrichissement organisationnel (EF-ING-03, EF-ING-05).
 */
public interface CanonicalDataNormalizer {

    NormalizedResourceRecord normalize(RawCloudBillingDto rawDto);

    NormalizedResourceRecord enrichOrganizationalTags(NormalizedResourceRecord record, RawCloudBillingDto rawDto);
}
