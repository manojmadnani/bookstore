package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** There is no total or price field: the server always calculates every amount. */
public record OrderCreate(
        @NotNull @Min(1) Long addressId,
        @Pattern(regexp = "^[A-Za-z0-9]{1,30}$") String couponCode,
        @Min(0) Integer pointsToUse) {
}
