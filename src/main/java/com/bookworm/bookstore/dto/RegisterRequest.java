package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** There is no role field, so a caller cannot choose a role. */
public record RegisterRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull @Size(min = 8, max = 72) String password) {

    /** Hides the password if this object is ever printed. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + "]";
    }
}
