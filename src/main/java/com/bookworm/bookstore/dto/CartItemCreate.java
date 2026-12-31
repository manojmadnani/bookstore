package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CartItemCreate(@NotNull @Min(1) Long bookId,
        @NotNull @Min(value = 1, message = "must be 1 or more") Integer quantity) {
}
