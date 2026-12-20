package com.lsms.auth;

/** The three roles from the SRS. Google sign-in can only ever produce CUSTOMER. */
public enum Role {
    MANAGER, ATTENDANT, CUSTOMER;

    public static Role parse(String value) {
        if (value == null) return null;
        String v = value.trim().toUpperCase();
        if (v.contains("MANAGER") || v.contains("OWNER")) return MANAGER;
        if (v.contains("ATTENDANT") || v.contains("CASHIER")) return ATTENDANT;
        if (v.equals("CUSTOMER")) return CUSTOMER;
        return null;
    }
}
