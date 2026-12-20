package com.lsms.inventory;

import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.Docs;

import java.time.Instant;

/** A consumable (FR-016). low = stock at or below the reorder level (FR-018). */
public record InventoryItem(String id, String name, String unit, double stockQty, double reorderLevel,
                            Instant updatedAt, boolean low) {
    static InventoryItem from(DocumentSnapshot d) {
        double stock = Docs.dbl(d, "stockQty");
        double reorder = Docs.dbl(d, "reorderLevel");
        return new InventoryItem(d.getId(), Docs.str(d, "name"), Docs.str(d, "unit"), stock, reorder,
                Docs.instant(d, "updatedAt"), stock <= reorder);
    }
}
