package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/** There is no total field: the server always calculates every amount. */
public record QuoteRequest(
        @Pattern(regexp = "^[A-Za-z0-9]{1,30}$") String couponCode,
        @Min(0) Integer pointsToUse) {
}
