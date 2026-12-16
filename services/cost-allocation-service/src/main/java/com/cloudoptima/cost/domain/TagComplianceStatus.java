package com.cloudoptima.cost.domain;

/**
 * Tag compliance status based on the minimal tagging policy (team and environment).
 */
public enum TagComplianceStatus {
    COMPLIANT,
    PARTIALLY_TAGGED,
    UNTAGGED
}
