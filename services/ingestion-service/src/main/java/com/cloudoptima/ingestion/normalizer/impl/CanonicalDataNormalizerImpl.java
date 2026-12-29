package com.cloudoptima.ingestion.normalizer.impl;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.model.ResourceType;
import com.cloudoptima.ingestion.normalizer.CanonicalDataNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Component
public class CanonicalDataNormalizerImpl implements CanonicalDataNormalizer {

    private static final Pattern AZURE_NC_FAMILY_PATTERN =
            Pattern.compile("(?:^|[^a-z0-9])(?:standard_)?nc\\d+");

    private final Clock clock;

    @Autowired
    public CanonicalDataNormalizerImpl() {
        this(Clock.systemUTC());
    }

    public CanonicalDataNormalizerImpl(Clock clock) {
        this.clock = clock;
    }

    @Override
    public NormalizedResourceRecord normalize(RawCloudBillingDto rawDto) {
        ResourceType mappedType = mapNativeResourceType(rawDto.getNativeServiceType());
        Instant now = Instant.now(clock);
        String utcYearMonth = YearMonth.from(now.atOffset(ZoneOffset.UTC)).toString();
        String idempotencyKey = buildIdempotencyKey(
                rawDto.getProvider().name(),
                rawDto.getExternalResourceId(),
                utcYearMonth
        );

        NormalizedResourceRecord record = NormalizedResourceRecord.builder()
                .externalResourceId(rawDto.getExternalResourceId())
                .provider(rawDto.getProvider())
                .resourceType(mappedType)
                .region(rawDto.getRegion())
                .owner(rawDto.getOwner() != null ? rawDto.getOwner() : "unassigned")
                .resourceState(rawDto.getState() != null ? rawDto.getState() : "unknown")
                .billingAmount(rawDto.getCostAmount())
                .currency(rawDto.getCurrency() != null ? rawDto.getCurrency() : "USD")
                .usageQuantity(rawDto.getUsageAmount() != null ? rawDto.getUsageAmount() : 0.0)
                .usageUnit(rawDto.getUsageUnit() != null ? rawDto.getUsageUnit() : "Units")
                .cpuUtilization(rawDto.getCpuPercent() != null ? rawDto.getCpuPercent() : 0.0)
                .memoryUtilization(rawDto.getMemoryPercent() != null ? rawDto.getMemoryPercent() : 0.0)
                .storageGb(rawDto.getStorageGb() != null ? rawDto.getStorageGb() : 0.0)
                .networkMbps(rawDto.getNetworkMbps() != null ? rawDto.getNetworkMbps() : 0.0)
                .attached(rawDto.getAttached() != null ? rawDto.getAttached() : Boolean.TRUE)
                .idempotencyKey(idempotencyKey)
                .checkpointToken(rawDto.getCheckpointToken())
                .collectedAt(now)
                .build();

        return enrichOrganizationalTags(record, rawDto);
    }

    @Override
    public NormalizedResourceRecord enrichOrganizationalTags(NormalizedResourceRecord record, RawCloudBillingDto rawDto) {
        Map<String, String> tags = rawDto.getRawTags() != null ? rawDto.getRawTags() : Map.of();
        String team = extractTag(tags, "team", "Team", "squad");
        String product = extractTag(tags, "product", "Application", "app", "service");
        String env = extractTag(tags, "environment", "Environment", "env", "Env");

        record.setTeamTag(team != null ? team.toLowerCase(Locale.ROOT) : "shared-platform");
        record.setProductTag(product != null ? product.toLowerCase(Locale.ROOT) : "core-infra");
        record.setEnvironmentTag(env != null ? env.toLowerCase(Locale.ROOT) : "unknown");
        return record;
    }

    private ResourceType mapNativeResourceType(String nativeType) {
        String lower = nativeType.toLowerCase(Locale.ROOT);
        if (lower.contains("p4d") || lower.contains("gpu") || AZURE_NC_FAMILY_PATTERN.matcher(lower).find()) {
            return ResourceType.GPU_INSTANCE;
        }
        if (lower.contains("ebs") || lower.contains("disk") || lower.contains("storage")) {
            return ResourceType.STORAGE_DISK;
        }
        if (lower.contains("snapshot")) {
            return ResourceType.SNAPSHOT;
        }
        if (lower.contains("ipaddress") || lower.contains("eip") || lower.contains("publicip")) {
            return ResourceType.ELASTIC_IP;
        }
        if (lower.contains("rds") || lower.contains("sql") || lower.contains("database")) {
            return ResourceType.DATABASE;
        }
        if (lower.contains("eks") || lower.contains("aks") || lower.contains("kubernetes")) {
            return ResourceType.KUBERNETES_NODE;
        }
        return ResourceType.COMPUTE_VM;
    }

    private String extractTag(Map<String, String> tags, String... candidateKeys) {
        for (String key : candidateKeys) {
            if (tags.containsKey(key) && tags.get(key) != null && !tags.get(key).isBlank()) {
                return tags.get(key);
            }
        }
        return null;
    }

    private String buildIdempotencyKey(String provider, String resourceId, String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((provider + "|" + resourceId + "|" + token).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return provider + "-" + resourceId.hashCode() + "-" + token;
        }
    }
}
