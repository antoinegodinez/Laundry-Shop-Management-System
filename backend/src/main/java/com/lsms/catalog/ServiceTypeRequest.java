package com.lsms.catalog;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ServiceTypeRequest(
        @NotBlank(message = "Service name is required.") @Size(max = 120) String name,
        @NotBlank(message = "Pricing unit is required.") @Pattern(regexp = "kg|piece", message = "Pricing unit must be kg or piece.") String pricingUnit,
        @NotNull(message = "Unit rate is required.") @DecimalMin(value = "0.01", message = "Unit rate must be greater than 0.")
        @Digits(integer = 7, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal unitRate,
        @NotNull(message = "Minimum quantity is required.") @DecimalMin(value = "0", message = "Minimum quantity cannot be negative.") Double minQuantity,
        @NotNull(message = "Turnaround hours is required.") @Min(value = 1, message = "Turnaround must be at least 1 hour.")
        @Max(value = 720, message = "Turnaround cannot exceed 720 hours.") Integer turnaroundHours,
        Boolean active) {}
