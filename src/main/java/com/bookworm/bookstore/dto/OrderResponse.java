package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Order;
import com.bookworm.bookstore.entity.OrderItem;
import com.bookworm.bookstore.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** Everything here comes from the copy stored in the order, not from the current book or address. */
public record OrderResponse(Long id, OrderStatus status, ShippingAddress shippingAddress,
        List<OrderItemResponse> items, BigDecimal subtotal, BigDecimal tax, BigDecimal deliveryCharge,
        String couponCode, BigDecimal discount, int pointsUsed, BigDecimal total, LocalDate estimatedDeliveryDate,
        Instant createdAt, Instant confirmedAt, Instant cancelledAt) {

    public record ShippingAddress(String firstName, String lastName, String email, String phone,
            String addressLine, String city, String state, String country, String pinCode) {
    }

    public record OrderItemResponse(Long bookId, String title, BigDecimal unitPrice, int quantity,
            BigDecimal lineTotal) {

        static OrderItemResponse from(OrderItem i) {
            return new OrderItemResponse(i.getBook().getId(), i.getTitle(), i.getUnitPrice(), i.getQuantity(),
                    i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())).setScale(2));
        }
    }

    public static OrderResponse from(Order o) {
        ShippingAddress address = new ShippingAddress(o.getShipFirstName(), o.getShipLastName(), o.getShipEmail(),
                o.getShipPhone(), o.getShipAddressLine(), o.getShipCity(), o.getShipState(), o.getShipCountry(),
                o.getShipPinCode());
        List<OrderItemResponse> items = o.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId))
                .map(OrderItemResponse::from).toList();
        return new OrderResponse(o.getId(), o.getStatus(), address, items, o.getSubtotal(), o.getTax(),
                o.getDeliveryCharge(), o.getCouponCode(), o.getDiscount(), o.getPointsUsed(), o.getTotal(),
                o.getEstimatedDeliveryDate(), o.getCreatedAt(), o.getConfirmedAt(), o.getCancelledAt());
    }
}
