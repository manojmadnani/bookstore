package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.CartItem;
import java.math.BigDecimal;

/** {@code lineTotal} is the current book price x quantity. */
public record CartItemResponse(Long id, BookResponse book, int quantity, BigDecimal lineTotal) {

    public static CartItemResponse from(CartItem item) {
        BigDecimal lineTotal = item.getBook().getPrice().multiply(BigDecimal.valueOf(item.getQuantity()))
                .setScale(2);
        return new CartItemResponse(item.getId(), BookResponse.from(item.getBook()), item.getQuantity(), lineTotal);
    }
}
