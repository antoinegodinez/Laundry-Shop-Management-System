package com.lsms.common;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;

import java.time.Instant;
import java.util.Date;

/** Small helpers to read typed values out of Firestore documents and convert timestamps. */
public final class Docs {
    private Docs() {}

    public static String str(DocumentSnapshot d, String field) {
        Object v = d.get(field);
        return v == null ? null : v.toString();
    }

    public static long lng(DocumentSnapshot d, String field) {
        Object v = d.get(field);
        return v instanceof Number n ? n.longValue() : 0L;
    }

    public static double dbl(DocumentSnapshot d, String field) {
        Object v = d.get(field);
        return v instanceof Number n ? n.doubleValue() : 0.0;
    }

    public static boolean bool(DocumentSnapshot d, String field) {
        return Boolean.TRUE.equals(d.getBoolean(field));
    }

    public static Instant instant(DocumentSnapshot d, String field) {
        Timestamp ts = d.getTimestamp(field);
        return ts == null ? null : ts.toDate().toInstant();
    }

    public static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.of(Date.from(instant));
    }

    public static Timestamp now() {
        return Timestamp.now();
    }
}
