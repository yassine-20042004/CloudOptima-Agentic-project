package com.cloudoptima.cost.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Target share for splitting shared infrastructure costs across multiple business units.
 */
public record SplitShare(
        @NotBlank String team,
        String product,
        String environment,
        @NotBlank String costCenterCode,
        @NotNull @DecimalMin("0.01") @DecimalMax("100.00") BigDecimal percentage
) {
}
