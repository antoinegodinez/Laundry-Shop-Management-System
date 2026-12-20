package com.lsms.orders;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Query;
import com.lsms.auth.AuthUser;
import com.lsms.auth.Role;
import com.lsms.catalog.CatalogService;
import com.lsms.catalog.ServiceType;
import com.lsms.common.AppException;
import com.lsms.common.Counters;
import com.lsms.common.Docs;
import com.lsms.common.Money;
import com.lsms.config.FirestoreProvider;
import com.lsms.customers.Customer;
import com.lsms.customers.CustomerService;
import com.lsms.notifications.EmailResult;
import com.lsms.notifications.NotificationService;
import com.lsms.notifications.ReceiptEmail;
import com.lsms.payments.PaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Orders module (core feature): order intake and pricing, tracking codes, workflow stages,
 * claim rules, and receipts. Talks to other modules only through their services:
 * CustomerService, CatalogService, PaymentService and NotificationService.
 */
@Service
public class OrderService {
    private final FirestoreProvider fs;
    private final Counters counters;
    private final CustomerService customers;
    private final CatalogService catalog;
    private final PaymentService payments;
    private final NotificationService notifications;
    private final ZoneId zone;
    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyMMdd");
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");

    public OrderService(FirestoreProvider fs, Counters counters, CustomerService customers, CatalogService catalog,
                        PaymentService payments, NotificationService notifications,
                        @Value("${lsms.timezone}") String timezone) {
        this.fs = fs;
        this.counters = counters;
        this.customers = customers;
        this.catalog = catalog;
        this.payments = payments;
        this.notifications = notifications;
        this.zone = ZoneId.of(timezone);
    }

    private CollectionReference col() {
        return fs.db().collection("orders");
    }

    // ------------------------------------------------------------------ create (FR-008, FR-009, FR-013)

    public OrderDtos.OrderCreated create(OrderDtos.CreateOrderRequest req, AuthUser by) {
        Customer customer = customers.get(req.customerId());
        if (req.sendEmail() && (customer.email() == null || customer.email().isBlank())) {
            throw AppException.field("sendEmail", "This customer has no email address on file. Add one or untick \"Email receipt\".");
        }
        Map<String, ServiceType> services = catalog.getActive(req.items().stream().map(OrderDtos.ItemRequest::serviceId).toList());

        // Price every line: billed quantity = max(entered quantity, service minimum).
        List<Map<String, Object>> items = new ArrayList<>();
        long totalCents = 0;
        int turnaround = 0;
        for (OrderDtos.ItemRequest line : req.items()) {
            ServiceType s = services.get(line.serviceId());
            long subtotal = s.subtotalCents(line.quantity());
            Map<String, Object> item = new HashMap<>();
            item.put("serviceId", s.id());
            item.put("serviceName", s.name());
            item.put("pricingUnit", s.pricingUnit());
            item.put("quantity", line.quantity());
            item.put("billedQuantity", s.billedQuantity(line.quantity()));
            item.put("appliedRateCents", s.unitRateCents());
            item.put("subtotalCents", subtotal);
            items.add(item);
            totalCents += subtotal;
            turnaround = Math.max(turnaround, s.turnaroundHours());
        }

        long payCents = req.initialPayment() == null ? 0 : Money.toCents(req.initialPayment());
        String method = payCents > 0 ? PaymentService.normaliseMethod(req.paymentMethod()) : null;
        if (payCents > totalCents) {
            throw AppException.field("initialPayment", "Payment cannot be more than the total of ₱" + Money.toPesos(totalCents) + ".");
        }

        Instant now = Instant.now();
        Instant due = now.plus(Math.max(turnaround, 1), ChronoUnit.HOURS);
        DocumentReference ref = col().document();
        DocumentReference counter = counters.ref("orders");
        final long total = totalCents;

        // One transaction: order number, order, first status log entry and optional down payment (NFR-006).
        fs.transaction(tx -> {
            long no = counters.read(tx, counter);
            String tracking = "LSMS-" + CODE_DATE.format(now.atZone(zone)) + "-" + String.format("%04d", no);
            Map<String, Object> data = new HashMap<>();
            data.put("orderNo", no);
            data.put("trackingCode", tracking);
            data.put("customerId", customer.id());
            data.put("customerName", customer.fullName());
            data.put("customerPhone", customer.phone());
            data.put("customerEmail", customer.email());
            data.put("createdByUserId", by.id());
            data.put("createdByName", by.name());
            data.put("status", OrderStatus.RECEIVED);
            data.put("items", items);
            data.put("totalCents", total);
            data.put("paidCents", payCents);
            data.put("balanceCents", total - payCents);
            data.put("specialNotes", req.specialNotes() == null ? "" : req.specialNotes().trim());
            data.put("receivedAt", Docs.ts(now));
            data.put("dueAt", Docs.ts(due));
            data.put("claimedAt", null);
            tx.set(ref, data);
            tx.set(ref.collection("statusLog").document(), logEntry(null, OrderStatus.RECEIVED, by, "Order created"));
            counters.advance(tx, counter, no);
            if (payCents > 0) payments.addToTransaction(tx, ref.getId(), tracking, payCents, method, by);
            return null;
        });

        Order order = get(ref.getId());
        // Only AFTER the order is safely saved do we try the external email service.
        EmailResult email = req.sendEmail() ? notifications.sendReceipt(receiptOf(order)) : EmailResult.notRequested();
        return new OrderDtos.OrderCreated(order, email);
    }

    // ------------------------------------------------------------------ read

    public Order get(String id) {
        DocumentSnapshot d = fs.await(col().document(id).get());
        if (!d.exists()) throw AppException.notFound("Order");
        return Order.from(d);
    }

    public OrderDtos.OrderDetail detail(String id) {
        Order order = get(id);
        List<OrderDtos.StatusLogEntry> log = fs.await(col().document(id).collection("statusLog").get()).getDocuments().stream()
                .map(d -> new OrderDtos.StatusLogEntry(Docs.str(d, "fromStatus"), Docs.str(d, "toStatus"),
                        Docs.str(d, "changedByName"), Docs.str(d, "note"), Docs.instant(d, "changedAt")))
                .sorted(Comparator.comparing(OrderDtos.StatusLogEntry::changedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        return new OrderDtos.OrderDetail(order, log, payments.forOrder(id), notifications.forOrder(id));
    }

    public List<Order> all() {
        return fs.await(col().get()).getDocuments().stream().map(Order::from).toList();
    }

    /** FR-011: find orders by tracking code or customer name; optional status and overdue filters (FR-012). */
    public List<Order> search(String q, String status, boolean overdueOnly) {
        String term = q == null ? "" : q.trim().toLowerCase();
        return all().stream()
                .filter(o -> term.isEmpty()
                        || (o.trackingCode() != null && o.trackingCode().toLowerCase().contains(term))
                        || (o.customerName() != null && o.customerName().toLowerCase().contains(term)))
                .filter(o -> status == null || status.isBlank() || status.equals(o.status())
                        || ("ACTIVE".equals(status) && !OrderStatus.CLAIMED.equals(o.status())))
                .filter(o -> !overdueOnly || o.overdue())
                .sorted(Comparator.comparing(Order::receivedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public List<Order> forCustomer(String customerId) {
        return fs.await(col().whereEqualTo("customerId", customerId).get()).getDocuments().stream().map(Order::from)
                .sorted(Comparator.comparing(Order::receivedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** FR-021: public lookup needs BOTH the tracking code and the registered phone number. */
    public OrderDtos.PublicTracking track(String code, String phone) {
        String digits = phone == null ? "" : phone.replaceAll("[^0-9]", "");
        if (code == null || code.isBlank() || digits.length() < 7) {
            throw AppException.badRequest("Enter your tracking code and the phone number you registered with.");
        }
        Query q = col().whereEqualTo("trackingCode", code.trim().toUpperCase()).limit(1);
        var docs = fs.await(q.get()).getDocuments();
        AppException notFound = AppException.notFound("No order matching that tracking code and phone number");
        if (docs.isEmpty()) throw notFound;
        Order o = Order.from(docs.get(0));
        String orderDigits = o.customerPhone() == null ? "" : o.customerPhone().replaceAll("[^0-9]", "");
        if (!orderDigits.endsWith(digits.length() > 10 ? digits.substring(digits.length() - 10) : digits)) throw notFound;
        String first = o.customerName() == null ? "" : o.customerName().split(" ")[0];
        return new OrderDtos.PublicTracking(o.trackingCode(), first, o.status(), OrderStatus.STAGES,
                o.receivedAt(), o.dueAt(), o.claimedAt(), o.balance());
    }

    // ------------------------------------------------------------------ workflow (FR-010, FR-011, FR-015)

    public Order advance(String id, String overrideNote, AuthUser by) {
        DocumentReference ref = col().document(id);
        fs.transaction(tx -> {
            DocumentSnapshot d = fs.txGet(tx.get(ref));
            if (!d.exists()) throw AppException.notFound("Order");
            String current = Docs.str(d, "status");
            String next = OrderStatus.next(current);
            if (next == null) throw AppException.conflict("This order is already claimed.");
            long balance = Docs.lng(d, "balanceCents");
            String note = overrideNote == null ? "" : overrideNote.trim();
            if (OrderStatus.CLAIMED.equals(next) && balance > 0) {
                if (by.role() != Role.MANAGER) {
                    throw AppException.conflict("Cannot release this order: balance of ₱" + Money.toPesos(balance)
                            + " is still due. Record the payment first, or ask a manager to override.");
                }
                if (note.isEmpty()) {
                    throw new AppException(org.springframework.http.HttpStatus.CONFLICT,
                            "Balance of ₱" + Money.toPesos(balance) + " is still due. Enter an override note to release it anyway.",
                            Map.of("overrideNote", "An override note is required to release an unpaid order."));
                }
            }
            Map<String, Object> changes = new HashMap<>();
            changes.put("status", next);
            if (OrderStatus.CLAIMED.equals(next)) changes.put("claimedAt", Docs.now());
            tx.update(ref, changes);
            String logNote = OrderStatus.CLAIMED.equals(next) && balance > 0 ? "Manager override: " + note : (note.isEmpty() ? null : note);
            tx.set(ref.collection("statusLog").document(), logEntry(current, next, by, logNote));
            return null;
        });
        return get(id);
    }

    // ------------------------------------------------------------------ payments (FR-013)

    public Order recordPayment(String id, OrderDtos.PaymentRequest req, AuthUser by) {
        String method = PaymentService.normaliseMethod(req.method());
        long amount = Money.toCents(req.amount());
        DocumentReference ref = col().document(id);
        fs.transaction(tx -> {
            DocumentSnapshot d = fs.txGet(tx.get(ref));
            if (!d.exists()) throw AppException.notFound("Order");
            long balance = Docs.lng(d, "balanceCents");
            if (balance <= 0) throw AppException.conflict("This order is already fully paid.");
            if (amount > balance) {
                throw AppException.field("amount", "Amount is more than the balance due of ₱" + Money.toPesos(balance) + ".");
            }
            tx.update(ref, Map.of("paidCents", Docs.lng(d, "paidCents") + amount, "balanceCents", balance - amount));
            payments.addToTransaction(tx, id, Docs.str(d, "trackingCode"), amount, method, by);
            return null;
        });
        return get(id);
    }

    // ------------------------------------------------------------------ receipt email (re-send / retry)

    public EmailResult emailReceipt(String id) {
        Order order = get(id);
        if (order.customerEmail() == null || order.customerEmail().isBlank()) {
            // The customer may have added an email after the order was created.
            Customer c = customers.get(order.customerId());
            if (c.email() == null || c.email().isBlank()) {
                throw AppException.field("email", "This customer has no email address on file.");
            }
            fs.await(col().document(id).update("customerEmail", c.email()));
            order = get(id);
        }
        return notifications.sendReceipt(receiptOf(order));
    }

    private ReceiptEmail receiptOf(Order o) {
        String itemsText = o.items().stream()
                .map(i -> String.format("%s: %s %s x ₱%s = ₱%s", i.serviceName(), trim(i.billedQuantity()), i.pricingUnit(),
                        i.appliedRate(), i.subtotal()))
                .collect(Collectors.joining("\n"));
        String due = o.dueAt() == null ? "" : HUMAN.format(o.dueAt().atZone(zone));
        return new ReceiptEmail(o.id(), o.trackingCode(), o.customerName(), o.customerEmail(), itemsText,
                "₱" + o.total(), "₱" + o.paid(), "₱" + o.balance(), due, o.status());
    }

    private static String trim(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private Map<String, Object> logEntry(String from, String to, AuthUser by, String note) {
        Map<String, Object> m = new HashMap<>();
        m.put("fromStatus", from);
        m.put("toStatus", to);
        m.put("changedByUserId", by.id());
        m.put("changedByName", by.name());
        m.put("note", note);
        m.put("changedAt", Docs.now());
        return m;
    }
}
