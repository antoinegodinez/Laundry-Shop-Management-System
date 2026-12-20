package com.lsms.users;

import com.google.cloud.firestore.DocumentSnapshot;
import com.lsms.auth.Role;
import com.lsms.common.Docs;

import java.time.Instant;

/** A staff account stored in the Firestore "users" collection. */
public record StaffUser(String id, String username, String passwordHash, String fullName, Role role,
                        boolean active, int failedAttempts, Instant lockedUntil, Instant lastLoginAt, Instant createdAt) {

    static StaffUser from(DocumentSnapshot d) {
        return new StaffUser(d.getId(), Docs.str(d, "username"), Docs.str(d, "passwordHash"), Docs.str(d, "fullName"),
                Role.parse(Docs.str(d, "role")), Docs.bool(d, "active"), (int) Docs.lng(d, "failedAttempts"),
                Docs.instant(d, "lockedUntil"), Docs.instant(d, "lastLoginAt"), Docs.instant(d, "createdAt"));
    }

    /** What the API returns: never includes the password hash. */
    public record View(String id, String username, String fullName, Role role, boolean active,
                       Instant lastLoginAt, Instant createdAt, boolean locked) {}

    public View view() {
        boolean locked = lockedUntil != null && lockedUntil.isAfter(Instant.now());
        return new View(id, username, fullName, role, active, lastLoginAt, createdAt, locked);
    }
}
