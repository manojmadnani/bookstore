package com.bookworm.bookstore.dto;

/** The payment record and the order after it. The order has the books, the total and the delivery date. */
public record PaymentResult(PaymentResponse payment, OrderResponse order) {
}
