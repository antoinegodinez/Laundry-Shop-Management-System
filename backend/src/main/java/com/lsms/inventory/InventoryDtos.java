package com.lsms.inventory;

import jakarta.validation.constraints.*;

import java.time.Instant;

public final class InventoryDtos {
    private InventoryDtos() {}

    public record ItemRequest(
            @NotBlank(message = "Item name is required.") @Size(max = 120) String name,
            @NotBlank(message = "Unit is required.") @Size(max = 40) String unit,
            @NotNull(message = "Reorder level is required.") @DecimalMin(value = "0", message = "Reorder level cannot be negative.") Double reorderLevel,
            @DecimalMin(value = "0", message = "Starting stock cannot be negative.") Double stockQty) {}

    public record AdjustRequest(
            @NotBlank(message = "Choose Restock or Usage.") @Pattern(regexp = "RESTOCK|USAGE", message = "Type must be RESTOCK or USAGE.") String type,
            @NotNull(message = "Enter a quantity.") @DecimalMin(value = "0.01", message = "Quantity must be greater than 0.")
            @DecimalMax(value = "100000", message = "Quantity is too large.") Double quantity,
            @Size(max = 200, message = "Note is too long.") String note) {}

    public record Transaction(String id, String itemId, String itemName, String reason, double changeQty,
                              double stockAfter, String userName, String note, Instant createdAt) {}
}
