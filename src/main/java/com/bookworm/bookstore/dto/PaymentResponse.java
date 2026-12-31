package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Payment;
import com.bookworm.bookstore.entity.PaymentMethod;
import com.bookworm.bookstore.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(Long id, Long orderId, PaymentMethod method, PaymentStatus status, BigDecimal amount,
        String reference, Instant createdAt, Instant refundedAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getOrder().getId(), p.getMethod(), p.getStatus(), p.getAmount(),
                p.getReference(), p.getCreatedAt(), p.getRefundedAt());
    }
}
