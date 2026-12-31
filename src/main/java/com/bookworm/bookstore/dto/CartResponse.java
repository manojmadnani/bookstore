package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.CartItem;
import java.math.BigDecimal;
import java.util.List;

public record CartResponse(List<CartItemResponse> items, BigDecimal subtotal) {

    public static CartResponse from(List<CartItem> lines) {
        List<CartItemResponse> items = lines.stream().map(CartItemResponse::from).toList();
        BigDecimal subtotal = items.stream().map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        return new CartResponse(items, subtotal);
    }
}
