package com.lsms.inventory;

import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Query;
import com.lsms.auth.AuthUser;
import com.lsms.common.AppException;
import com.lsms.common.Docs;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Service;

import java.util.*;

/** Inventory module: owns "inventory" and "inventoryTransactions" (FR-016 to FR-018). */
@Service
public class InventoryService {
    private final FirestoreProvider fs;

    public InventoryService(FirestoreProvider fs) {
        this.fs = fs;
    }

    private CollectionReference items() {
        return fs.db().collection("inventory");
    }

    private CollectionReference txns() {
        return fs.db().collection("inventoryTransactions");
    }

    public List<InventoryItem> list() {
        return fs.await(items().get()).getDocuments().stream().map(InventoryItem::from)
                .sorted(Comparator.comparing(InventoryItem::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public List<InventoryItem> lowStock() {
        return list().stream().filter(InventoryItem::low).toList();
    }

    public InventoryItem get(String id) {
        DocumentSnapshot d = fs.await(items().document(id).get());
        if (!d.exists()) throw AppException.notFound("Inventory item");
        return InventoryItem.from(d);
    }

    public InventoryItem create(InventoryDtos.ItemRequest req) {
        boolean exists = list().stream().anyMatch(i -> i.name().equalsIgnoreCase(req.name().trim()));
        if (exists) throw AppException.field("name", "An item with this name already exists.");
        DocumentReference ref = items().document();
        Map<String, Object> data = new HashMap<>();
        data.put("name", req.name().trim());
        data.put("unit", req.unit().trim());
        data.put("reorderLevel", req.reorderLevel());
        data.put("stockQty", req.stockQty() == null ? 0.0 : req.stockQty());
        data.put("updatedAt", Docs.now());
        fs.await(ref.set(data));
        return get(ref.getId());
    }

    /** Manager changes the name, unit or reorder threshold. Stock is only changed through adjust(). */
    public InventoryItem updateSettings(String id, InventoryDtos.ItemRequest req) {
        get(id);
        fs.await(items().document(id).update(Map.of("name", req.name().trim(), "unit", req.unit().trim(),
                "reorderLevel", req.reorderLevel(), "updatedAt", Docs.now())));
        return get(id);
    }

    /** FR-017: restock adds, usage subtracts. Item and its history entry are saved in one transaction. */
    public InventoryItem adjust(String id, InventoryDtos.AdjustRequest req, AuthUser by) {
        DocumentReference ref = items().document(id);
        fs.transaction(tx -> {
            DocumentSnapshot d = fs.txGet(tx.get(ref));
            if (!d.exists()) throw AppException.notFound("Inventory item");
            double stock = Docs.dbl(d, "stockQty");
            double change = "RESTOCK".equals(req.type()) ? req.quantity() : -req.quantity();
            double after = Math.round((stock + change) * 100.0) / 100.0;
            if (after < 0) {
                throw AppException.field("quantity", "Not enough stock. Only " + stock + " " + Docs.str(d, "unit") + " left.");
            }
            tx.update(ref, Map.of("stockQty", after, "updatedAt", Docs.now()));
            Map<String, Object> t = new HashMap<>();
            t.put("itemId", id);
            t.put("itemName", Docs.str(d, "name"));
            t.put("reason", req.type());
            t.put("changeQty", change);
            t.put("stockAfter", after);
            t.put("userId", by.id());
            t.put("userName", by.name());
            t.put("note", req.note() == null ? "" : req.note().trim());
            t.put("createdAt", Docs.now());
            tx.set(txns().document(), t);
            return null;
        });
        return get(id);
    }

    public List<InventoryDtos.Transaction> recentTransactions(int limit) {
        Query q = txns().orderBy("createdAt", Query.Direction.DESCENDING).limit(limit);
        return fs.await(q.get()).getDocuments().stream()
                .map(d -> new InventoryDtos.Transaction(d.getId(), Docs.str(d, "itemId"), Docs.str(d, "itemName"),
                        Docs.str(d, "reason"), Docs.dbl(d, "changeQty"), Docs.dbl(d, "stockAfter"),
                        Docs.str(d, "userName"), Docs.str(d, "note"), Docs.instant(d, "createdAt")))
                .toList();
    }
}
