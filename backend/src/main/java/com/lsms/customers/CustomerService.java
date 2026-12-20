package com.lsms.customers;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.AppException;
import com.lsms.common.Counters;
import com.lsms.common.Docs;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Customer module: owns the "customers" collection. */
@Service
public class CustomerService {
    private final FirestoreProvider fs;
    private final Counters counters;

    public CustomerService(FirestoreProvider fs, Counters counters) {
        this.fs = fs;
        this.counters = counters;
    }

    private CollectionReference col() {
        return fs.db().collection("customers");
    }

    /** FR-005: search by name, phone number or customer number. The shop has few customers, so we filter in memory. */
    public List<Customer> search(String q) {
        List<Customer> all = fs.await(col().get()).getDocuments().stream().map(Customer::from).toList();
        String term = q == null ? "" : q.trim().toLowerCase();
        String digits = term.replaceAll("[^0-9]", "");
        return all.stream()
                .filter(c -> term.isEmpty()
                        || (c.fullName() != null && c.fullName().toLowerCase().contains(term))
                        || (!digits.isEmpty() && c.phone() != null && c.phone().replaceAll("[^0-9]", "").contains(digits))
                        || (!digits.isEmpty() && String.valueOf(c.customerNo()).equals(digits))
                        || (c.email() != null && c.email().contains(term)))
                .sorted(Comparator.comparing(Customer::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Customer get(String id) {
        DocumentSnapshot d = fs.await(col().document(id).get());
        if (!d.exists()) throw AppException.notFound("Customer");
        return Customer.from(d);
    }

    public Optional<Customer> findByEmail(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        var q = fs.await(col().whereEqualTo("email", email.trim().toLowerCase()).limit(1).get());
        return q.isEmpty() ? Optional.empty() : Optional.of(Customer.from(q.getDocuments().get(0)));
    }

    public Customer create(CustomerRequest req) {
        String email = normaliseEmail(req.email());
        ensureEmailFree(email, null);
        DocumentReference ref = col().document();
        DocumentReference counter = counters.ref("customers");
        fs.transaction(tx -> {
            long no = counters.read(tx, counter);
            Map<String, Object> data = fields(req, email);
            data.put("customerNo", no);
            data.put("createdAt", Docs.now());
            tx.set(ref, data);
            counters.advance(tx, counter, no);
            return null;
        });
        return get(ref.getId());
    }

    public Customer update(String id, CustomerRequest req) {
        get(id);
        String email = normaliseEmail(req.email());
        ensureEmailFree(email, id);
        fs.await(col().document(id).update(fields(req, email)));
        return get(id);
    }

    private Map<String, Object> fields(CustomerRequest req, String email) {
        Map<String, Object> data = new HashMap<>();
        data.put("fullName", req.fullName().trim());
        data.put("fullNameLower", req.fullName().trim().toLowerCase());
        data.put("phone", req.phone().trim());
        data.put("email", email);
        data.put("addressNotes", req.addressNotes() == null ? "" : req.addressNotes().trim());
        return data;
    }

    private String normaliseEmail(String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase();
    }

    private void ensureEmailFree(String email, String selfId) {
        if (email == null) return;
        findByEmail(email).filter(c -> !c.id().equals(selfId)).ifPresent(c -> {
            throw AppException.field("email", "Another customer already uses this email.");
        });
    }
}
