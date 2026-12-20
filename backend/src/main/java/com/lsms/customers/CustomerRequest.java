package com.lsms.customers;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank(message = "Full name is required.") @Size(max = 150, message = "Full name is too long.") String fullName,
        @NotBlank(message = "Contact number is required.")
        @Pattern(regexp = "^\\+?[0-9][0-9\\s-]{6,18}$", message = "Enter a valid contact number, e.g. 09171234567.")
        String phone,
        @Email(message = "Enter a valid email address.") @Size(max = 255) String email,
        @Size(max = 500, message = "Notes are too long.") String addressNotes) {}
