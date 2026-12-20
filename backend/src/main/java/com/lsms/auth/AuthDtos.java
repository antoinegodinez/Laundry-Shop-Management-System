package com.lsms.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(@NotBlank(message = "Username is required.") String username,
                               @NotBlank(message = "Password is required.") String password) {}

    public record GoogleLoginRequest(@NotBlank(message = "Google ID token is required.") String idToken) {}

    public record ChangePasswordRequest(@NotBlank(message = "Current password is required.") String currentPassword,
                                        @NotBlank(message = "New password is required.")
                                        @Size(min = 8, message = "New password must be at least 8 characters.") String newPassword) {}

    public record LoginResponse(String token, AuthUser user, String login, long expiresInMinutes) {}
}
