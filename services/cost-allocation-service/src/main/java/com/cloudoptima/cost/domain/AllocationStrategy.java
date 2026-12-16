package com.cloudoptima.cost.domain;

/**
 * Rule matching strategy for cost imputation.
 */
public enum AllocationStrategy {
    TAG_MATCH,
    RESOURCE_PATTERN,
    SHARED_SPLIT
}
