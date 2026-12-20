package com.lsms.users;

import com.lsms.auth.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Staff account management. Only a Shop Manager may use these endpoints (FR-002). */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('MANAGER')")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    public List<StaffUser.View> list() {
        return users.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StaffUser.View create(@Valid @RequestBody UserRequests.Create req) {
        return users.create(req);
    }

    @PatchMapping("/{id}")
    public StaffUser.View update(@PathVariable String id, @RequestBody UserRequests.Update req) {
        return users.update(id, req, CurrentUser.get().id());
    }
}
