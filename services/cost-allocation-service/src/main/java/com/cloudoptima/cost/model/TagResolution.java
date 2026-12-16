package com.cloudoptima.cost.model;

import com.cloudoptima.cost.domain.TagComplianceStatus;

import java.util.List;
import java.util.Map;

/**
 * Result of normalizing raw resource tags and evaluating minimal tagging compliance.
 */
public record TagResolution(
        Map<String, String> normalizedTags,
        String team,
        String product,
        String environment,
        String costCenterCode,
        TagComplianceStatus complianceStatus,
        boolean inferredFromNaming,
        List<String> missingRequiredTags
) {
}
