package com.lsms.notifications;

import com.google.cloud.firestore.DocumentReference;
import com.lsms.common.Docs;
import com.lsms.config.FirestoreProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * Notifications module: emails claim receipts through EmailJS and records EVERY attempt in the
 * Firestore "emailNotifications" collection. It never throws for email problems: the caller always
 * gets an EmailResult, so a failing email can never undo an order or payment.
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final EmailJsClient emailJs;
    private final FirestoreProvider fs;

    public NotificationService(EmailJsClient emailJs, FirestoreProvider fs) {
        this.emailJs = emailJs;
        this.fs = fs;
    }

    public EmailResult sendReceipt(ReceiptEmail r) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("to_email", r.customerEmail());
        params.put("to_name", r.customerName());
        params.put("tracking_code", r.trackingCode());
        params.put("items", r.itemsText());
        params.put("total", r.total());
        params.put("paid", r.paid());
        params.put("balance", r.balance());
        params.put("due_at", r.dueAt());
        params.put("status", r.status());
        params.put("shop_name", "LSMS Laundry Shop");

        EmailResult result = emailJs.send(params);
        String userMessage = switch (result.status()) {
            case SENT -> "Receipt emailed to " + r.customerEmail() + ".";
            default -> "NOT_CONFIGURED".equals(result.reason())
                    ? "Receipt email is not set up on the server. You can print the receipt instead."
                    : "Receipt email could not be sent (email service unavailable). You can print the receipt or retry.";
        };
        EmailResult forUser = new EmailResult(result.status(), result.providerStatusCode(), result.reason(), userMessage);
        record(r, result);
        return forUser;
    }

    private void record(ReceiptEmail r, EmailResult result) {
        try {
            DocumentReference ref = fs.db().collection("emailNotifications").document();
            Map<String, Object> data = new HashMap<>();
            data.put("orderId", r.orderId());
            data.put("trackingCode", r.trackingCode());
            data.put("recipient", r.customerEmail());
            data.put("status", result.status().name());
            data.put("reason", result.reason());
            data.put("providerStatusCode", result.providerStatusCode());
            data.put("providerMessage", result.message());
            data.put("attemptedAt", Docs.now());
            fs.await(ref.set(data));
        } catch (RuntimeException e) {
            log.warn("Could not record email attempt for order {}: {}", r.orderId(), e.getMessage());
        }
    }

    public record EmailLog(String id, String recipient, String status, String reason, Integer providerStatusCode,
                           Instant attemptedAt) {}

    public List<EmailLog> forOrder(String orderId) {
        return fs.await(fs.db().collection("emailNotifications").whereEqualTo("orderId", orderId).get())
                .getDocuments().stream()
                .map(d -> new EmailLog(d.getId(), Docs.str(d, "recipient"), Docs.str(d, "status"), Docs.str(d, "reason"),
                        d.getLong("providerStatusCode") == null ? null : d.getLong("providerStatusCode").intValue(),
                        Docs.instant(d, "attemptedAt")))
                .sorted(Comparator.comparing(EmailLog::attemptedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public boolean isConfigured() {
        return emailJs.isConfigured();
    }
}
