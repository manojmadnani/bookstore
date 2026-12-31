package com.bookworm.bookstore.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record QuoteResponse(List<CartItemResponse> items, BigDecimal subtotal, BigDecimal taxRate, BigDecimal tax,
        BigDecimal deliveryCharge, String couponCode, BigDecimal discount, int pointsUsed, BigDecimal total,
        int giftPointsAvailable, LocalDate estimatedDeliveryDate) {
}
