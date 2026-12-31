package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Order;
import java.util.List;
import org.springframework.data.domain.Page;

/** A page of orders. {@code page} starts at 1. */
public record OrderPage(List<OrderResponse> items, int page, int size, long totalItems, int totalPages) {

    public static OrderPage from(Page<Order> page) {
        return new OrderPage(page.getContent().stream().map(OrderResponse::from).toList(),
                page.getNumber() + 1, page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
