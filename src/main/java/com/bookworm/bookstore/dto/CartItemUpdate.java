package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CartItemUpdate(@NotNull @Min(value = 1, message = "must be 1 or more") Integer quantity) {
}
