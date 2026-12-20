package com.lsms.auth;

import com.lsms.common.AppException;
import com.lsms.common.Docs;
import com.lsms.customers.CustomerService;
import com.lsms.users.StaffUser;
import com.lsms.users.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

/** Login rules: username/password for staff with lockout (FR-001, FR-003), Google sign-in for customers. */
@Service
public class AuthService {
    private static final String BAD_LOGIN = "Invalid username or password.";

    private final UserService users;
    private final CustomerService customers;
    private final PasswordService passwords;
    private final JwtService jwt;
    private final GoogleTokenClient google;
    private final int maxAttempts;
    private final int lockMinutes;

    public AuthService(UserService users, CustomerService customers, PasswordService passwords, JwtService jwt,
                       GoogleTokenClient google,
                       @Value("${lsms.security.max-failed-attempts}") int maxAttempts,
                       @Value("${lsms.security.lock-minutes}") int lockMinutes) {
        this.users = users;
        this.customers = customers;
        this.passwords = passwords;
        this.jwt = jwt;
        this.google = google;
        this.maxAttempts = maxAttempts;
        this.lockMinutes = lockMinutes;
    }

    public AuthDtos.LoginResponse login(String username, String password) {
        StaffUser u = users.findByUsername(username)
                .orElseThrow(() -> new AppException(HttpStatus.UNAUTHORIZED, BAD_LOGIN));
        Instant now = Instant.now();
        if (u.lockedUntil() != null && u.lockedUntil().isAfter(now)) {
            long mins = Math.max(1, ChronoUnit.MINUTES.between(now, u.lockedUntil()) + 1);
            throw new AppException(HttpStatus.LOCKED,
                    "Account temporarily locked after " + maxAttempts + " failed attempts. Try again in " + mins + " minute(s).");
        }
        if (!u.active()) {
            throw new AppException(HttpStatus.FORBIDDEN, "This account is deactivated. Please contact the shop manager.");
        }
        if (!passwords.matches(password, u.passwordHash())) {
            int attempts = u.failedAttempts() + 1;
            Map<String, Object> changes = new HashMap<>();
            changes.put("failedAttempts", attempts);
            if (attempts >= maxAttempts) {
                changes.put("lockedUntil", Docs.ts(now.plus(lockMinutes, ChronoUnit.MINUTES)));
                changes.put("failedAttempts", 0);
                users.recordLoginResult(u.id(), changes);
                throw new AppException(HttpStatus.LOCKED,
                        "Account locked for " + lockMinutes + " minutes after " + maxAttempts + " failed login attempts.");
            }
            users.recordLoginResult(u.id(), changes);
            throw new AppException(HttpStatus.UNAUTHORIZED, BAD_LOGIN);
        }
        Map<String, Object> changes = new HashMap<>();
        changes.put("failedAttempts", 0);
        changes.put("lockedUntil", null);
        changes.put("lastLoginAt", Docs.ts(now));
        if (passwords.isLegacy(u.passwordHash())) {
            changes.put("passwordHash", passwords.hash(password)); // upgrade old Flask hash to BCrypt
        }
        users.recordLoginResult(u.id(), changes);
        AuthUser au = new AuthUser(u.id(), u.fullName(), u.role());
        return new AuthDtos.LoginResponse(jwt.issue(au), au, u.username(), jwt.ttlMinutes());
    }

    /** Google sign-in: only customers whose email is on file get in, and only with the CUSTOMER role. */
    public AuthDtos.LoginResponse loginWithGoogle(String idToken) {
        GoogleIdentity identity = google.verify(idToken);
        var customer = customers.findByEmail(identity.email())
                .orElseThrow(() -> new AppException(HttpStatus.FORBIDDEN,
                        "No customer record uses " + identity.email() + ". Please ask the counter staff to add your email."));
        AuthUser au = new AuthUser(customer.id(), customer.fullName(), Role.CUSTOMER);
        return new AuthDtos.LoginResponse(jwt.issue(au), au, identity.email(), jwt.ttlMinutes());
    }
}
