package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.OrderResponse;
import com.bookworm.bookstore.dto.PaymentRequest;
import com.bookworm.bookstore.dto.PaymentResponse;
import com.bookworm.bookstore.dto.PaymentResult;
import com.bookworm.bookstore.entity.Order;
import com.bookworm.bookstore.entity.OrderItem;
import com.bookworm.bookstore.entity.OrderStatus;
import com.bookworm.bookstore.entity.Payment;
import com.bookworm.bookstore.entity.PaymentStatus;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.BookRepository;
import com.bookworm.bookstore.repository.CartItemRepository;
import com.bookworm.bookstore.repository.OrderRepository;
import com.bookworm.bookstore.repository.PaymentRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment and cancel. Each public method is one database transaction: if anything fails, nothing is
 * changed. The order row is locked first, so two requests for the same order run one after the other.
 * Stock and gift points are changed with conditional updates (see {@link BookRepository#reduceStock} and
 * {@link UserRepository#useGiftPoints}), so they cannot go below zero even for different orders paid at
 * the same time. Books are always touched in id order, so two payments cannot wait for each other.
 */
@Service
@Transactional
public class PaymentService {

    static final Duration CANCEL_WINDOW = Duration.ofHours(48);

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final BookRepository books;
    private final UserRepository users;
    private final CartItemRepository cartItems;
    private final Clock clock;

    public PaymentService(OrderRepository orders, PaymentRepository payments, BookRepository books,
            UserRepository users, CartItemRepository cartItems, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.books = books;
        this.users = users;
        this.cartItems = cartItems;
        this.clock = clock;
    }

    /** The amount paid is always the order total. A declined payment is saved and the order stays pending. */
    public PaymentResult pay(Long userId, Long orderId, PaymentRequest request) {
        Order order = lockOrder(userId, orderId);
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE",
                    "This order is not waiting for payment.");
        }
        if (request.succeeds()) {
            takeStock(order);
            if (order.getPointsUsed() > 0 && users.useGiftPoints(userId, order.getPointsUsed()) == 0) {
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_GIFT_POINTS",
                        "You no longer have enough gift points.");
            }
            removePaidBooksFromCart(userId, order);
            order.setStatus(OrderStatus.CONFIRMED);
            order.setConfirmedAt(Instant.now(clock));
            order.setEstimatedDeliveryDate(LocalDate.now(clock).plusDays(order.getItems().stream()
                    .mapToInt(i -> i.getBook().getDeliveryDays()).max().orElse(0)));
        }
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setMethod(request.method());
        payment.setStatus(request.succeeds() ? PaymentStatus.SUCCESS : PaymentStatus.DECLINED);
        payment.setAmount(order.getTotal());
        payment.setReference("PAY-" + UUID.randomUUID().toString().replace("-", ""));
        payments.save(payment);
        return new PaymentResult(PaymentResponse.from(payment), OrderResponse.from(order));
    }

    /** Only a confirmed order, up to 48 hours after confirmation (exactly 48 hours is still allowed). */
    public OrderResponse cancel(Long userId, Long orderId) {
        Order order = lockOrder(userId, orderId);
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE",
                    "Only a confirmed order can be cancelled.");
        }
        Instant now = Instant.now(clock);
        if (now.isAfter(order.getConfirmedAt().plus(CANCEL_WINDOW))) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_WINDOW_EXPIRED",
                    "An order can be cancelled only within 48 hours of confirmation.");
        }
        for (OrderItem item : itemsInBookOrder(order)) {
            books.restoreStock(item.getBook().getId(), item.getQuantity());
        }
        if (order.getPointsUsed() > 0) {
            users.returnGiftPoints(userId, order.getPointsUsed());
        }
        Payment payment = payments.findByOrderIdAndStatus(order.getId(), PaymentStatus.SUCCESS).orElseThrow();
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundedAt(now);
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(now);
        return OrderResponse.from(order);
    }

    /**
     * Takes only the paid books off the cart: for each book of the order, the ordered quantity is subtracted
     * from its cart line, and the line is deleted when nothing is left. Other books, and copies added after
     * the order was created, stay in the cart.
     */
    private void removePaidBooksFromCart(Long userId, Order order) {
        for (OrderItem item : order.getItems()) {
            cartItems.findByUserIdAndBookId(userId, item.getBook().getId()).ifPresent(line -> {
                int left = line.getQuantity() - item.getQuantity();
                if (left > 0) {
                    line.setQuantity(left);
                } else {
                    cartItems.delete(line);
                }
            });
        }
    }

    /** An order of another user is treated as not found. */
    private Order lockOrder(Long userId, Long orderId) {
        return orders.findForUpdate(orderId, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "No order with this id."));
    }

    private void takeStock(Order order) {
        for (OrderItem item : itemsInBookOrder(order)) {
            Long bookId = item.getBook().getId();
            if (books.reduceStock(bookId, item.getQuantity()) == 0) {
                if (!books.isActive(bookId)) {
                    throw new ApiException(HttpStatus.CONFLICT, "BOOK_UNAVAILABLE",
                            "\"" + item.getTitle() + "\" is no longer available.");
                }
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "Only " + books.currentStock(bookId) + " copies of \"" + item.getTitle()
                                + "\" are in stock.");
            }
        }
    }

    private static List<OrderItem> itemsInBookOrder(Order order) {
        return order.getItems().stream().sorted(Comparator.comparing(i -> i.getBook().getId())).toList();
    }
}
