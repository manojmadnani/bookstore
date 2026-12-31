package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Only a method and a test token. There is no amount (the order total is used) and no card data. */
public record PaymentRequest(
        @NotNull PaymentMethod method,
        @NotNull @Pattern(regexp = "tok_success|tok_decline") String token) {

    public boolean succeeds() {
        return "tok_success".equals(token);
    }
}
