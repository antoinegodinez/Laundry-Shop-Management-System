package com.lsms.orders;

import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.Docs;
import com.lsms.common.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A laundry order as returned by the API. Money is converted from centavos to pesos here. */
public record Order(String id, String trackingCode, String customerId, String customerName, String customerPhone,
                    String customerEmail, String status, String nextStatus, List<Item> items,
                    BigDecimal total, BigDecimal paid, BigDecimal balance, String specialNotes,
                    Instant receivedAt, Instant dueAt, Instant claimedAt, boolean overdue,
                    String createdByName) {

    public record Item(String serviceId, String serviceName, String pricingUnit, double quantity,
                       double billedQuantity, BigDecimal appliedRate, BigDecimal subtotal) {}

    long balanceCents() {
        return balance.movePointRight(2).longValueExact();
    }

    @SuppressWarnings("unchecked")
    static Order from(DocumentSnapshot d) {
        List<Item> items = new ArrayList<>();
        Object raw = d.get("items");
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                Map<String, Object> m = (Map<String, Object>) o;
                items.add(new Item((String) m.get("serviceId"), (String) m.get("serviceName"), (String) m.get("pricingUnit"),
                        num(m.get("quantity")), num(m.get("billedQuantity")),
                        Money.toPesos((long) num(m.get("appliedRateCents"))), Money.toPesos((long) num(m.get("subtotalCents")))));
            }
        }
        String status = Docs.str(d, "status");
        Instant due = Docs.instant(d, "dueAt");
        boolean active = !OrderStatus.CLAIMED.equals(status) && !OrderStatus.READY.equals(status);
        boolean overdue = active && due != null && due.isBefore(Instant.now());
        return new Order(d.getId(), Docs.str(d, "trackingCode"), Docs.str(d, "customerId"), Docs.str(d, "customerName"),
                Docs.str(d, "customerPhone"), Docs.str(d, "customerEmail"), status, OrderStatus.next(status), items,
                Money.toPesos(Docs.lng(d, "totalCents")), Money.toPesos(Docs.lng(d, "paidCents")),
                Money.toPesos(Docs.lng(d, "balanceCents")), Docs.str(d, "specialNotes"),
                Docs.instant(d, "receivedAt"), due, Docs.instant(d, "claimedAt"), overdue, Docs.str(d, "createdByName"));
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }
}
