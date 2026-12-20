package com.lsms.auth;

/** The logged-in person, rebuilt from the JWT on every request. For customers, id is the customer document ID. */
public record AuthUser(String id, String name, Role role) {
    public boolean isManager() { return role == Role.MANAGER; }
    public boolean isStaff() { return role == Role.MANAGER || role == Role.ATTENDANT; }
}
