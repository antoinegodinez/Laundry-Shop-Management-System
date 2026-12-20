package com.lsms.payments;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.Transaction;
import com.lsms.auth.AuthUser;
import com.lsms.common.AppException;
import com.lsms.common.Docs;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Payments module: owns the "payments" collection (FR-013).
 * The orders module calls addToTransaction() so the payment and the order's new balance
 * are saved together in ONE Firestore transaction (NFR-006).
 */
@Service
public class PaymentService {
    public static final Set<String> METHODS = Set.of("Cash", "E-Wallet/Bank Transfer");
    private final FirestoreProvider fs;

    public PaymentService(FirestoreProvider fs) {
        this.fs = fs;
    }

    private CollectionReference col() {
        return fs.db().collection("payments");
    }

    public static String normaliseMethod(String method) {
        if (method == null) throw AppException.field("method", "Payment method is required.");
        return METHODS.stream().filter(m -> m.equalsIgnoreCase(method.trim())).findFirst()
                .orElseThrow(() -> AppException.field("method", "Payment method must be Cash or E-Wallet/Bank Transfer."));
    }

    /** Write phase of a transaction started by the orders module. */
    public void addToTransaction(Transaction tx, String orderId, String trackingCode, long amountCents,
                                 String method, AuthUser by) {
        DocumentReference ref = col().document();
        Map<String, Object> data = new HashMap<>();
        data.put("orderId", orderId);
        data.put("trackingCode", trackingCode);
        data.put("amountCents", amountCents);
        data.put("method", method);
        data.put("receivedByUserId", by.id());
        data.put("receivedByName", by.name());
        data.put("paidAt", Docs.now());
        tx.set(ref, data);
    }

    public List<Payment> forOrder(String orderId) {
        return fs.await(col().whereEqualTo("orderId", orderId).get()).getDocuments().stream().map(Payment::from)
                .sorted(Comparator.comparing(Payment::paidAt, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** Used by the reports module: payments received from 'from' (inclusive) to 'to' (exclusive). */
    public List<Payment> between(Instant from, Instant to) {
        Query q = col().whereGreaterThanOrEqualTo("paidAt", Docs.ts(from)).whereLessThan("paidAt", Docs.ts(to));
        return fs.await(q.get()).getDocuments().stream().map(Payment::from).toList();
    }
}
