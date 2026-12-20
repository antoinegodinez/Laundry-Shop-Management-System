package com.lsms.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money is stored as whole centavos (long) so totals never suffer from floating-point errors. */
public final class Money {
    private Money() {}

    public static long toCents(BigDecimal pesos) {
        return pesos.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    public static BigDecimal toPesos(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }
}
