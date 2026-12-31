package com.bookworm.bookstore.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CartItemUpdate(@NotNull @Min(1) Integer quantity) {
}
