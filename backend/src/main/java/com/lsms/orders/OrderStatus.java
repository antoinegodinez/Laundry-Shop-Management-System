package com.lsms.orders;

import java.util.List;

/** The six workflow stages from the SRS, in order (FR-010). */
public final class OrderStatus {
    private OrderStatus() {}

    public static final String RECEIVED = "Received";
    public static final String READY = "Ready for Pickup";
    public static final String CLAIMED = "Claimed";
    public static final List<String> STAGES = List.of(RECEIVED, "Washing", "Drying", "Folding/Pressing", READY, CLAIMED);

    public static String next(String current) {
        int i = STAGES.indexOf(current);
        return i >= 0 && i + 1 < STAGES.size() ? STAGES.get(i + 1) : null;
    }
}
