package com.lsms.auth;

import com.lsms.users.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final UserService users;

    public AuthController(AuthService auth, UserService users) {
        this.auth = auth;
        this.users = users;
    }

    /** Staff login with username and password. */
    @PostMapping("/login")
    public AuthDtos.LoginResponse login(@Valid @RequestBody AuthDtos.LoginRequest req) {
        return auth.login(req.username(), req.password());
    }

    /** Customer login with a Google ID token (verified with Google by the backend). */
    @PostMapping("/google")
    public AuthDtos.LoginResponse google(@Valid @RequestBody AuthDtos.GoogleLoginRequest req) {
        return auth.loginWithGoogle(req.idToken());
    }

    @GetMapping("/me")
    public AuthUser me() {
        return CurrentUser.get();
    }

    @PostMapping("/password")
    @PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody AuthDtos.ChangePasswordRequest req) {
        users.changeOwnPassword(CurrentUser.get().id(), req.currentPassword(), req.newPassword());
        return ResponseEntity.noContent().build();
    }
}
