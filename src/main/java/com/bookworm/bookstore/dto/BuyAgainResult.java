package com.bookworm.bookstore.dto;

import java.util.List;

/** {@code added} are the cart lines that were made or increased; {@code skipped} are the books not added. */
public record BuyAgainResult(List<CartItemResponse> added, List<Skipped> skipped, CartResponse cart) {

    /** {@code reason} is BOOK_UNAVAILABLE or INSUFFICIENT_STOCK. */
    public record Skipped(Long bookId, String title, String reason) {
    }
}
