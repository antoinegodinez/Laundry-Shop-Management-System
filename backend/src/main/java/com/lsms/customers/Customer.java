package com.lsms.customers;

import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.Docs;

import java.time.Instant;

/** A customer profile (FR-004). customerNo is the short number staff can search by (FR-005). */
public record Customer(String id, long customerNo, String fullName, String phone, String email,
                       String addressNotes, Instant createdAt) {
    static Customer from(DocumentSnapshot d) {
        return new Customer(d.getId(), Docs.lng(d, "customerNo"), Docs.str(d, "fullName"), Docs.str(d, "phone"),
                Docs.str(d, "email"), Docs.str(d, "addressNotes"), Docs.instant(d, "createdAt"));
    }
}
