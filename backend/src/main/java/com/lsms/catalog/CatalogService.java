package com.lsms.catalog;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.common.AppException;
import com.lsms.common.Money;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Service;

import java.util.*;

/** Catalog module: owns the "services" collection (service types and pricing). */
@Service
public class CatalogService {
    private final FirestoreProvider fs;

    public CatalogService(FirestoreProvider fs) {
        this.fs = fs;
    }

    private CollectionReference col() {
        return fs.db().collection("services");
    }

    public List<ServiceType> list(boolean activeOnly) {
        return fs.await(col().get()).getDocuments().stream().map(ServiceType::from)
                .filter(s -> !activeOnly || s.active())
                .sorted(Comparator.comparing(ServiceType::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public ServiceType get(String id) {
        DocumentSnapshot d = fs.await(col().document(id).get());
        if (!d.exists()) throw AppException.notFound("Service");
        return ServiceType.from(d);
    }

    /** Used by the orders module to price a new order. Rejects unknown or inactive services. */
    public Map<String, ServiceType> getActive(Collection<String> ids) {
        Map<String, ServiceType> result = new HashMap<>();
        for (String id : new HashSet<>(ids)) {
            ServiceType s = get(id);
            if (!s.active()) throw AppException.badRequest("The service \"" + s.name() + "\" is no longer offered.");
            result.put(id, s);
        }
        return result;
    }

    public ServiceType create(ServiceTypeRequest req) {
        var ref = col().document();
        fs.await(ref.set(fields(req, true)));
        return get(ref.getId());
    }

    public ServiceType update(String id, ServiceTypeRequest req) {
        ServiceType existing = get(id);
        fs.await(col().document(id).set(fields(req, req.active() == null ? existing.active() : req.active())));
        return get(id);
    }

    private Map<String, Object> fields(ServiceTypeRequest req, boolean active) {
        Map<String, Object> data = new HashMap<>();
        data.put("name", req.name().trim());
        data.put("pricingUnit", req.pricingUnit());
        data.put("unitRateCents", Money.toCents(req.unitRate()));
        data.put("minQuantity", req.minQuantity());
        data.put("turnaroundHours", req.turnaroundHours());
        data.put("active", active);
        return data;
    }
}
