package com.cloudoptima.cost.domain;

/**
 * Provenance of a computed cost allocation entry.
 */
public enum AllocationSource {
    DIRECT_TAG,
    RULE_INFERRED,
    SHARED_SPLIT,
    UNALLOCATED
}
