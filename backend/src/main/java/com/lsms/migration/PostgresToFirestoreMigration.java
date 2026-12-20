package com.lsms.migration;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.lsms.auth.Role;
import com.lsms.common.Docs;
import com.lsms.config.FirestoreProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.*;
import java.time.ZoneId;
import java.util.*;

/**
 * ONE-TIME migration from the old PostgreSQL database (lsms_db) to Firestore.
 * Run with:  mvn spring-boot:run -Dspring-boot.run.profiles=migrate
 *
 * Safe to run more than once: every migrated document keeps a legacy...Id field, and rows that were
 * already migrated are skipped. PostgreSQL is only READ, never changed. Only counts are printed.
 */
@Component
@Profile("migrate")
public class PostgresToFirestoreMigration implements CommandLineRunner {
    private final FirestoreProvider fs;
    private final String url, user, password;
    private final ZoneId zone;

    public PostgresToFirestoreMigration(FirestoreProvider fs,
                                        @Value("${lsms.legacy.url}") String url,
                                        @Value("${lsms.legacy.username:}") String user,
                                        @Value("${lsms.legacy.password:}") String password,
                                        @Value("${lsms.timezone}") String tz) {
        this.fs = fs;
        this.url = url;
        this.user = user;
        this.password = password;
        this.zone = ZoneId.of(tz);   // old timestamps were saved without a time zone, in Philippine time
    }

    @Override
    public void run(String... args) throws Exception {
        Firestore db = fs.db();
        try (Connection c = DriverManager.getConnection(url, user, password)) {
            Map<Integer, String> userIds = migrateUsers(c, db);
            Map<Integer, String[]> customerIds = migrateCustomers(c, db);
            Map<Integer, String[]> serviceIds = migrateServices(c, db);
            Map<Integer, String> orderIds = migrateOrders(c, db, userIds, customerIds, serviceIds);
            migratePayments(c, db, orderIds, userIds);
            migrateInventory(c, db);
            setCounter(db, "customers", maxOf(c, "select coalesce(max(customer_id),0) from customer"));
            setCounter(db, "orders", Math.max(maxOf(c, "select coalesce(max(order_id),0) from laundry_order"),
                    fs.await(db.collection("orders").get()).size()));
        }
        System.out.println("\nFirestore now contains:");
        for (String name : List.of("users", "customers", "services", "orders", "payments", "inventory")) {
            System.out.printf("  %-10s %d%n", name, fs.await(db.collection(name).get()).size());
        }
        System.out.println("Migration finished.");
    }

    // ---------------------------------------------------------------- helpers

    private Map<Object, String> existing(Firestore db, String collection, String legacyField) {
        Map<Object, String> map = new HashMap<>();
        QuerySnapshot q = fs.await(db.collection(collection).get());
        q.getDocuments().forEach(d -> {
            Long legacy = d.getLong(legacyField);
            if (legacy != null) map.put(legacy.intValue(), d.getId());
        });
        return map;
    }

    private com.google.cloud.Timestamp ts(Timestamp t) {
        return t == null ? null : Docs.ts(t.toLocalDateTime().atZone(zone).toInstant());
    }

    private static long cents(BigDecimal v) {
        return v == null ? 0 : v.movePointRight(2).longValue();
    }

    private static long maxOf(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private void setCounter(Firestore db, String name, long max) {
        DocumentReference ref = db.collection("counters").document(name);
        var snap = fs.await(ref.get());
        long current = snap.exists() && snap.getLong("next") != null ? snap.getLong("next") : 1;
        if (current <= max) fs.await(ref.set(Map.of("next", max + 1)));
    }

    private void commit(WriteBatch batch, int count) {
        if (count > 0) fs.await(batch.commit());
    }

    // ---------------------------------------------------------------- tables

    private Map<Integer, String> migrateUsers(Connection c, Firestore db) throws SQLException {
        Map<Object, String> done = existing(db, "users", "legacyUserId");
        Map<Integer, String> ids = new HashMap<>();
        CollectionReference col = db.collection("users");
        WriteBatch batch = db.batch();
        int added = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from user_account order by user_id")) {
            while (rs.next()) {
                int id = rs.getInt("user_id");
                if (done.containsKey(id)) { ids.put(id, done.get(id)); continue; }
                Role role = Role.parse(rs.getString("role"));
                DocumentReference ref = col.document();
                Map<String, Object> d = new HashMap<>();
                d.put("legacyUserId", id);
                d.put("username", rs.getString("username").trim().toLowerCase());
                d.put("passwordHash", rs.getString("password_hash"));
                d.put("fullName", rs.getString("full_name"));
                d.put("role", role == null ? Role.ATTENDANT.name() : role.name());
                d.put("active", rs.getBoolean("is_active"));
                d.put("failedAttempts", 0);
                d.put("lockedUntil", null);
                d.put("lastLoginAt", null);
                d.put("createdAt", ts(rs.getTimestamp("created_at")));
                batch.set(ref, d);
                ids.put(id, ref.getId());
                added++;
            }
        }
        commit(batch, added);
        System.out.println("users: added " + added + ", already migrated " + done.size());
        return ids;
    }

    private Map<Integer, String[]> migrateCustomers(Connection c, Firestore db) throws SQLException {
        Map<Object, String> done = existing(db, "customers", "legacyCustomerId");
        Map<Integer, String[]> ids = new HashMap<>();   // id -> {docId, name, phone}
        CollectionReference col = db.collection("customers");
        WriteBatch batch = db.batch();
        int added = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from customer order by customer_id")) {
            while (rs.next()) {
                int id = rs.getInt("customer_id");
                String name = rs.getString("full_name");
                String phone = rs.getString("phone_number");
                if (done.containsKey(id)) { ids.put(id, new String[]{done.get(id), name, phone}); continue; }
                DocumentReference ref = col.document();
                Map<String, Object> d = new HashMap<>();
                d.put("legacyCustomerId", id);
                d.put("customerNo", id);
                d.put("fullName", name);
                d.put("fullNameLower", name.toLowerCase());
                d.put("phone", phone);
                d.put("email", null);
                d.put("addressNotes", Objects.toString(rs.getString("address_notes"), ""));
                d.put("createdAt", ts(rs.getTimestamp("created_at")));
                batch.set(ref, d);
                ids.put(id, new String[]{ref.getId(), name, phone});
                added++;
            }
        }
        commit(batch, added);
        System.out.println("customers: added " + added + ", already migrated " + done.size());
        return ids;
    }

    private Map<Integer, String[]> migrateServices(Connection c, Firestore db) throws SQLException {
        Map<Object, String> done = existing(db, "services", "legacyServiceId");
        Map<Integer, String[]> ids = new HashMap<>();   // id -> {docId, name, unit}
        CollectionReference col = db.collection("services");
        WriteBatch batch = db.batch();
        int added = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from service_type order by service_id")) {
            while (rs.next()) {
                int id = rs.getInt("service_id");
                String name = rs.getString("service_name");
                String unit = rs.getString("pricing_unit");
                if (done.containsKey(id)) { ids.put(id, new String[]{done.get(id), name, unit}); continue; }
                DocumentReference ref = col.document();
                Map<String, Object> d = new HashMap<>();
                d.put("legacyServiceId", id);
                d.put("name", name);
                d.put("pricingUnit", unit);
                d.put("unitRateCents", cents(rs.getBigDecimal("unit_rate")));
                d.put("minQuantity", rs.getBigDecimal("min_quantity").doubleValue());
                d.put("turnaroundHours", rs.getInt("turnaround_hours"));
                d.put("active", rs.getBoolean("is_active"));
                batch.set(ref, d);
                ids.put(id, new String[]{ref.getId(), name, unit});
                added++;
            }
        }
        commit(batch, added);
        System.out.println("services: added " + added + ", already migrated " + done.size());
        return ids;
    }

    private Map<Integer, String> migrateOrders(Connection c, Firestore db, Map<Integer, String> userIds,
                                               Map<Integer, String[]> customers, Map<Integer, String[]> services) throws SQLException {
        Map<Object, String> done = existing(db, "orders", "legacyOrderId");
        Map<Integer, String> ids = new HashMap<>(Map.of());
        done.forEach((k, v) -> ids.put((Integer) k, v));

        // Items grouped by order
        Map<Integer, List<Map<String, Object>>> itemsByOrder = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from order_item order by order_item_id")) {
            while (rs.next()) {
                String[] svc = services.get(rs.getInt("service_id"));
                double qty = rs.getBigDecimal("quantity").doubleValue();
                Map<String, Object> item = new HashMap<>();
                item.put("serviceId", svc == null ? null : svc[0]);
                item.put("serviceName", svc == null ? "Unknown service" : svc[1]);
                item.put("pricingUnit", svc == null ? "" : svc[2]);
                item.put("quantity", qty);
                item.put("billedQuantity", qty);
                item.put("appliedRateCents", cents(rs.getBigDecimal("applied_rate")));
                item.put("subtotalCents", cents(rs.getBigDecimal("subtotal")));
                itemsByOrder.computeIfAbsent(rs.getInt("order_id"), k -> new ArrayList<>()).add(item);
            }
        }
        Map<Integer, String> userNames = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select user_id, full_name from user_account")) {
            while (rs.next()) userNames.put(rs.getInt(1), rs.getString(2));
        }

        CollectionReference col = db.collection("orders");
        WriteBatch batch = db.batch();
        int added = 0, inBatch = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from laundry_order order by order_id")) {
            while (rs.next()) {
                int id = rs.getInt("order_id");
                if (done.containsKey(id)) continue;
                String[] cust = customers.get(rs.getInt("customer_id"));
                int creator = rs.getInt("created_by_user_id");
                DocumentReference ref = col.document();
                Map<String, Object> d = new HashMap<>();
                d.put("legacyOrderId", id);
                d.put("orderNo", id);
                d.put("trackingCode", rs.getString("tracking_code").toUpperCase());
                d.put("customerId", cust == null ? null : cust[0]);
                d.put("customerName", cust == null ? "Unknown" : cust[1]);
                d.put("customerPhone", cust == null ? "" : cust[2]);
                d.put("customerEmail", null);
                d.put("createdByUserId", userIds.get(creator));
                d.put("createdByName", userNames.getOrDefault(creator, "Staff"));
                d.put("status", rs.getString("status"));
                d.put("items", itemsByOrder.getOrDefault(id, List.of()));
                d.put("totalCents", cents(rs.getBigDecimal("total_amount")));
                d.put("paidCents", cents(rs.getBigDecimal("amount_paid")));
                d.put("balanceCents", cents(rs.getBigDecimal("balance_due")));
                d.put("specialNotes", Objects.toString(rs.getString("special_notes"), ""));
                d.put("receivedAt", ts(rs.getTimestamp("received_at")));
                d.put("dueAt", ts(rs.getTimestamp("due_at")));
                d.put("claimedAt", ts(rs.getTimestamp("claimed_at")));
                batch.set(ref, d);
                Map<String, Object> log = new HashMap<>();
                log.put("fromStatus", null);
                log.put("toStatus", rs.getString("status"));
                log.put("changedByUserId", userIds.get(creator));
                log.put("changedByName", "System migration");
                log.put("note", "Migrated from PostgreSQL");
                log.put("changedAt", Docs.now());
                batch.set(ref.collection("statusLog").document(), log);
                ids.put(id, ref.getId());
                added++;
                inBatch += 2;
                if (inBatch >= 400) { fs.await(batch.commit()); batch = db.batch(); inBatch = 0; }
            }
        }
        commit(batch, inBatch);
        System.out.println("orders: added " + added + ", already migrated " + done.size());
        return ids;
    }

    private void migratePayments(Connection c, Firestore db, Map<Integer, String> orderIds, Map<Integer, String> userIds) throws SQLException {
        Map<Object, String> done = existing(db, "payments", "legacyPaymentId");
        Map<Integer, String> tracking = new HashMap<>();
        Map<Integer, String> userNames = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select order_id, tracking_code from laundry_order")) {
            while (rs.next()) tracking.put(rs.getInt(1), rs.getString(2).toUpperCase());
        }
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select user_id, full_name from user_account")) {
            while (rs.next()) userNames.put(rs.getInt(1), rs.getString(2));
        }
        CollectionReference col = db.collection("payments");
        WriteBatch batch = db.batch();
        int added = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from payment order by payment_id")) {
            while (rs.next()) {
                int id = rs.getInt("payment_id");
                if (done.containsKey(id)) continue;
                int order = rs.getInt("order_id");
                int by = rs.getInt("received_by_user_id");
                Map<String, Object> d = new HashMap<>();
                d.put("legacyPaymentId", id);
                d.put("orderId", orderIds.get(order));
                d.put("trackingCode", tracking.get(order));
                d.put("amountCents", cents(rs.getBigDecimal("amount")));
                String method = rs.getString("method");
                d.put("method", method != null && method.toLowerCase().contains("cash") ? "Cash" : "E-Wallet/Bank Transfer");
                d.put("receivedByUserId", userIds.get(by));
                d.put("receivedByName", userNames.getOrDefault(by, "Staff"));
                d.put("paidAt", ts(rs.getTimestamp("paid_at")));
                batch.set(col.document(), d);
                added++;
            }
        }
        commit(batch, added);
        System.out.println("payments: added " + added + ", already migrated " + done.size());
    }

    private void migrateInventory(Connection c, Firestore db) throws SQLException {
        Map<String, Boolean> names = new HashMap<>();
        fs.await(db.collection("inventory").get()).getDocuments()
                .forEach(d -> names.put(String.valueOf(d.getString("name")).toLowerCase(), true));
        CollectionReference col = db.collection("inventory");
        WriteBatch batch = db.batch();
        int added = 0;
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("select * from consumable_item order by item_id")) {
            while (rs.next()) {
                String name = rs.getString("item_name");
                if (names.containsKey(name.toLowerCase())) continue;
                Map<String, Object> d = new HashMap<>();
                d.put("name", name);
                d.put("unit", rs.getString("unit"));
                d.put("stockQty", rs.getBigDecimal("stock_qty").doubleValue());
                d.put("reorderLevel", rs.getBigDecimal("reorder_level").doubleValue());
                d.put("updatedAt", ts(rs.getTimestamp("updated_at")));
                batch.set(col.document(), d);
                names.put(name.toLowerCase(), true);
                added++;
            }
        }
        // Make sure the five SRS consumables exist (FR-016).
        Object[][] defaults = {{"Detergent", "kg", 20.0, 5.0}, {"Fabric Softener", "liters", 10.0, 3.0},
                {"Stain Remover", "bottles", 8.0, 2.0}, {"Hangers", "pieces", 100.0, 25.0}, {"Packaging Bags", "pieces", 200.0, 50.0}};
        for (Object[] row : defaults) {
            String keyword = ((String) row[0]).toLowerCase().replaceAll("s$", "");
            if (names.keySet().stream().anyMatch(n -> n.contains(keyword))) continue;   // e.g. "Liquid Detergent" covers "Detergent"
            Map<String, Object> d = new HashMap<>();
            d.put("name", row[0]);
            d.put("unit", row[1]);
            d.put("stockQty", row[2]);
            d.put("reorderLevel", row[3]);
            d.put("updatedAt", Docs.now());
            batch.set(col.document(), d);
            added++;
        }
        commit(batch, added);
        System.out.println("inventory: added " + added);
    }
}
