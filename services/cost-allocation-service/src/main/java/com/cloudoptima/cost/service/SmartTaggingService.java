package com.cloudoptima.cost.service;

import com.cloudoptima.cost.domain.TagComplianceStatus;
import com.cloudoptima.cost.model.TagResolution;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Normalizes multi-cloud tags, enforces minimal tagging policy (team and environment),
 * and performs smart naming-convention inference when explicit tags are incomplete.
 */
@Service
public class SmartTaggingService {

    private static final List<String> TEAM_KEYS = List.of("team", "owner-team", "squad", "tribe");
    private static final List<String> PRODUCT_KEYS = List.of("product", "app", "application", "service");
    private static final List<String> ENV_KEYS = List.of("environment", "env", "stage");
    private static final List<String> COST_CENTER_KEYS = List.of("cost-center", "costcenter", "cost_center");

    private static final Map<String, String> ENV_ALIASES = Map.of(
            "prod", "prod",
            "production", "prod",
            "prd", "prod",
            "staging", "staging",
            "stage", "staging",
            "stg", "staging",
            "dev", "dev",
            "development", "dev",
            "test", "test",
            "qa", "qa"
    );

    private static final Set<String> GENERIC_RESOURCE_TOKENS = Set.of(
            "aws", "azure", "ec2", "vm", "db", "rds", "s3", "aks", "eks", "k8s", "cluster", "disk", "vol", "ip", "nat"
    );

    /**
     * Resolves canonical organizational tags and compliance status for a cloud resource.
     */
    public TagResolution resolveTags(String externalResourceId, Map<String, String> rawTags) {
        Map<String, String> normalized = normalizeKeys(rawTags);

        String explicitTeam = firstPresent(normalized, TEAM_KEYS);
        String explicitProduct = firstPresent(normalized, PRODUCT_KEYS);
        String explicitEnv = normalizeEnvironmentValue(firstPresent(normalized, ENV_KEYS));
        String explicitCostCenter = normalizeUpper(firstPresent(normalized, COST_CENTER_KEYS));

        List<String> missingRequired = new ArrayList<>();
        if (explicitTeam == null) {
            missingRequired.add("team");
        }
        if (explicitEnv == null) {
            missingRequired.add("environment");
        }

        TagComplianceStatus complianceStatus = computeComplianceStatus(explicitTeam, explicitEnv, normalized);

        String inferredEnv = explicitEnv;
        String inferredProduct = explicitProduct;
        boolean inferredFromNaming = false;

        if (externalResourceId != null && !externalResourceId.isBlank()
                && (inferredEnv == null || inferredProduct == null)) {
            NamingHint hint = inferFromResourceName(externalResourceId);
            if (inferredEnv == null && hint.environment() != null) {
                inferredEnv = hint.environment();
                inferredFromNaming = true;
            }
            if (inferredProduct == null && hint.product() != null) {
                inferredProduct = hint.product();
                inferredFromNaming = true;
            }
        }

        return new TagResolution(
                normalized,
                explicitTeam,
                inferredProduct,
                inferredEnv,
                explicitCostCenter,
                complianceStatus,
                inferredFromNaming,
                List.copyOf(missingRequired)
        );
    }

    private TagComplianceStatus computeComplianceStatus(
            String explicitTeam,
            String explicitEnv,
            Map<String, String> normalized
    ) {
        if (explicitTeam != null && explicitEnv != null) {
            return TagComplianceStatus.COMPLIANT;
        }
        if (explicitTeam != null || explicitEnv != null || !normalized.isEmpty()) {
            return TagComplianceStatus.PARTIALLY_TAGGED;
        }
        return TagComplianceStatus.UNTAGGED;
    }

    private Map<String, String> normalizeKeys(Map<String, String> rawTags) {
        Map<String, String> result = new LinkedHashMap<>();
        if (rawTags == null || rawTags.isEmpty()) {
            return result;
        }
        for (Map.Entry<String, String> entry : rawTags.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String key = entry.getKey().trim().toLowerCase(Locale.ROOT);
            String value = entry.getValue().trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                result.put(key, value);
            }
        }
        return result;
    }

    private String firstPresent(Map<String, String> tags, List<String> candidateKeys) {
        for (String key : candidateKeys) {
            String value = tags.get(key);
            if (value != null && !value.isBlank()) {
                return value.toLowerCase(Locale.ROOT);
            }
        }
        return null;
    }

    private String normalizeEnvironmentValue(String rawEnv) {
        if (rawEnv == null) {
            return null;
        }
        return ENV_ALIASES.getOrDefault(rawEnv.toLowerCase(Locale.ROOT), rawEnv.toLowerCase(Locale.ROOT));
    }

    private String normalizeUpper(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    private NamingHint inferFromResourceName(String externalResourceId) {
        String resourceTail = externalResourceId;
        int lastSlash = resourceTail.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < resourceTail.length() - 1) {
            resourceTail = resourceTail.substring(lastSlash + 1);
        }
        String[] tokens = resourceTail.toLowerCase(Locale.ROOT).split("[-_.]");
        String env = null;
        String product = null;
        for (String token : tokens) {
            if (token.isBlank()) {
                continue;
            }
            if (env == null && ENV_ALIASES.containsKey(token)) {
                env = ENV_ALIASES.get(token);
                continue;
            }
            if (product == null && !GENERIC_RESOURCE_TOKENS.contains(token) && !token.matches("\\d+")) {
                product = token;
            }
        }
        return new NamingHint(env, product);
    }

    private record NamingHint(String environment, String product) {
    }
}
