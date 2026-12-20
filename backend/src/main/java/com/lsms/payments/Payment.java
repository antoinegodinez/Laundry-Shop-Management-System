package com.lsms.payments;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.Docs;
import com.lsms.common.Money;

import java.math.BigDecimal;
import java.time.Instant;

public record Payment(String id, String orderId, String trackingCode, @JsonIgnore long amountCents, String method,
                      String receivedByUserId, String receivedByName, Instant paidAt) {
    static Payment from(DocumentSnapshot d) {
        return new Payment(d.getId(), Docs.str(d, "orderId"), Docs.str(d, "trackingCode"), Docs.lng(d, "amountCents"),
                Docs.str(d, "method"), Docs.str(d, "receivedByUserId"), Docs.str(d, "receivedByName"), Docs.instant(d, "paidAt"));
    }

    public BigDecimal getAmount() {
        return Money.toPesos(amountCents);
    }
}
