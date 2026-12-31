package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.BuyAgainResult;
import com.bookworm.bookstore.dto.BuyAgainResult.Skipped;
import com.bookworm.bookstore.dto.CartItemResponse;
import com.bookworm.bookstore.dto.CartResponse;
import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.entity.CartItem;
import com.bookworm.bookstore.entity.Order;
import com.bookworm.bookstore.entity.OrderItem;
import com.bookworm.bookstore.entity.User;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.CartItemRepository;
import com.bookworm.bookstore.repository.OrderRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Adds the books of an old order to the cart of its owner. Works for an order in any status. */
@Service
@Transactional
public class BuyAgainService {

    private final OrderRepository orders;
    private final CartItemRepository cartItems;
    private final UserRepository users;

    public BuyAgainService(OrderRepository orders, CartItemRepository cartItems, UserRepository users) {
        this.orders = orders;
        this.cartItems = cartItems;
        this.users = users;
    }

    /**
     * A hidden book, or a book where the new cart quantity would be more than the stock, is skipped and
     * reported. If no book can be added, the answer is 409 NOTHING_ADDED and the cart is not changed.
     * The user row is locked first, the same as in {@link CartService#add}, so two requests of the same user
     * (buy again or add to cart) run one after the other and never make the same cart line twice.
     */
    public BuyAgainResult buyAgain(Long userId, Long orderId) {
        User user = users.findForUpdate(userId).orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sign in to continue."));
        Order order = orders.findByIdAndUserId(orderId, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "No order with this id."));
        List<CartItemResponse> added = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        for (OrderItem item : order.getItems().stream().sorted(Comparator.comparing(OrderItem::getId)).toList()) {
            Book book = item.getBook();
            if (!book.isActive()) {
                skipped.add(new Skipped(book.getId(), item.getTitle(), "BOOK_UNAVAILABLE"));
                continue;
            }
            Optional<CartItem> existing = cartItems.findByUserIdAndBookId(userId, book.getId());
            long newQuantity = (existing.isPresent() ? existing.get().getQuantity() : 0L) + item.getQuantity();
            if (newQuantity > book.getStock()) {
                skipped.add(new Skipped(book.getId(), item.getTitle(), "INSUFFICIENT_STOCK"));
                continue;
            }
            CartItem line = existing.orElseGet(() -> {
                CartItem created = new CartItem();
                created.setUser(user);
                created.setBook(book);
                return created;
            });
            line.setQuantity((int) newQuantity);
            added.add(CartItemResponse.from(cartItems.save(line)));
        }
        if (added.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "NOTHING_ADDED", "None of the books could be added.");
        }
        return new BuyAgainResult(added, skipped, CartResponse.from(cartItems.findByUserIdOrderByIdAsc(userId)));
    }
}
