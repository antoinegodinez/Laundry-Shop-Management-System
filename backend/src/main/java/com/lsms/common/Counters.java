package com.lsms.common;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.lsms.config.FirestoreProvider;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Sequence numbers kept in the "counters" collection, read and bumped inside a transaction. */
@Component
public class Counters {
    private final FirestoreProvider fs;

    public Counters(FirestoreProvider fs) {
        this.fs = fs;
    }

    public DocumentReference ref(String name) {
        Firestore db = fs.db();
        return db.collection("counters").document(name);
    }

    /** Call during the READ phase of a transaction; returns the number to use. */
    public long read(Transaction tx, DocumentReference counter) {
        DocumentSnapshot snap = fs.txGet(tx.get(counter));
        Long next = snap.exists() ? snap.getLong("next") : null;
        return next == null ? 1 : next;
    }

    /** Call during the WRITE phase of the same transaction. */
    public void advance(Transaction tx, DocumentReference counter, long used) {
        tx.set(counter, Map.of("next", used + 1));
    }
}
