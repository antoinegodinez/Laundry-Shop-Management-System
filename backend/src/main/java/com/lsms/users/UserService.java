package com.lsms.users;

import com.lsms.auth.PasswordService;
import com.lsms.auth.Role;
import com.lsms.common.AppException;
import com.lsms.common.Docs;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Staff account management (Manager only, FR-002). Other modules use this service, never the repository. */
@Service
public class UserService {
    private final UserRepository repo;
    private final PasswordService passwords;

    public UserService(UserRepository repo, PasswordService passwords) {
        this.repo = repo;
        this.passwords = passwords;
    }

    public Optional<StaffUser> findByUsername(String username) { return repo.findByUsername(username); }

    public StaffUser get(String id) {
        return repo.findById(id).orElseThrow(() -> AppException.notFound("Staff account"));
    }

    public List<StaffUser.View> list() {
        return repo.findAll().stream().map(StaffUser::view).toList();
    }

    public StaffUser.View create(UserRequests.Create req) {
        String username = req.username().trim().toLowerCase();
        if (repo.findByUsername(username).isPresent()) {
            throw AppException.field("username", "This username is already taken.");
        }
        Role role = Role.parse(req.role());
        if (role == null || role == Role.CUSTOMER) throw AppException.field("role", "Role must be MANAGER or ATTENDANT.");
        Map<String, Object> data = new HashMap<>();
        data.put("username", username);
        data.put("passwordHash", passwords.hash(req.password()));
        data.put("fullName", req.fullName().trim());
        data.put("role", role.name());
        data.put("active", true);
        data.put("failedAttempts", 0);
        data.put("lockedUntil", null);
        data.put("lastLoginAt", null);
        data.put("createdAt", Docs.now());
        return get(repo.create(data)).view();
    }

    public StaffUser.View update(String id, UserRequests.Update req, String currentUserId) {
        get(id);
        Map<String, Object> changes = new HashMap<>();
        if (req.fullName() != null && !req.fullName().isBlank()) changes.put("fullName", req.fullName().trim());
        if (req.role() != null) {
            Role role = Role.parse(req.role());
            if (role == null || role == Role.CUSTOMER) throw AppException.field("role", "Role must be MANAGER or ATTENDANT.");
            if (id.equals(currentUserId) && role != Role.MANAGER) throw AppException.badRequest("You cannot remove your own manager role.");
            changes.put("role", role.name());
        }
        if (req.active() != null) {
            if (id.equals(currentUserId) && !req.active()) throw AppException.badRequest("You cannot deactivate your own account.");
            changes.put("active", req.active());
        }
        if (req.newPassword() != null && !req.newPassword().isBlank()) {
            if (req.newPassword().length() < 8) throw AppException.field("newPassword", "Password must be at least 8 characters.");
            changes.put("passwordHash", passwords.hash(req.newPassword()));
        }
        if (Boolean.TRUE.equals(req.unlock())) {
            changes.put("failedAttempts", 0);
            changes.put("lockedUntil", null);
        }
        if (!changes.isEmpty()) repo.update(id, changes);
        return get(id).view();
    }

    /** Used by the auth module to record login results (FR-003). */
    public void recordLoginResult(String id, Map<String, Object> changes) {
        repo.update(id, changes);
    }

    public void changeOwnPassword(String id, String current, String next) {
        StaffUser u = get(id);
        if (!passwords.matches(current, u.passwordHash())) throw AppException.field("currentPassword", "Current password is incorrect.");
        repo.update(id, Map.of("passwordHash", passwords.hash(next)));
    }
}
