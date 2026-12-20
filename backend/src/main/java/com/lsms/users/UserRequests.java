package com.lsms.users;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request bodies for the staff account endpoints, with validation rules. */
public final class UserRequests {
    private UserRequests() {}

    public record Create(
            @NotBlank(message = "Username is required.")
            @Pattern(regexp = "^[A-Za-z0-9._-]{3,40}$", message = "Use 3-40 letters, numbers, dots, dashes or underscores.")
            String username,
            @NotBlank(message = "Full name is required.") @Size(max = 150, message = "Full name is too long.") String fullName,
            @NotBlank(message = "Role is required.") String role,
            @NotBlank(message = "Password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String password) {}

    public record Update(String fullName, String role, Boolean active, String newPassword, Boolean unlock) {}
}
