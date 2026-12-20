package com.lsms.catalog;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.Docs;
import com.lsms.common.Money;

import java.math.BigDecimal;

/** A laundry service with its price rule (FR-006). */
public record ServiceType(String id, String name, String pricingUnit, @JsonIgnore long unitRateCents,
                          double minQuantity, int turnaroundHours, boolean active) {
    static ServiceType from(DocumentSnapshot d) {
        return new ServiceType(d.getId(), Docs.str(d, "name"), Docs.str(d, "pricingUnit"), Docs.lng(d, "unitRateCents"),
                Docs.dbl(d, "minQuantity"), (int) Docs.lng(d, "turnaroundHours"), Docs.bool(d, "active"));
    }

    public BigDecimal getUnitRate() {
        return Money.toPesos(unitRateCents);
    }

    /** Quantity actually charged: never less than the service's minimum (e.g. 2 kg billed as 3 kg). */
    public double billedQuantity(double quantity) {
        return Math.max(quantity, minQuantity);
    }

    /** Line subtotal in centavos, rounded to the nearest centavo. */
    public long subtotalCents(double quantity) {
        return Math.round(billedQuantity(quantity) * unitRateCents);
    }
}
