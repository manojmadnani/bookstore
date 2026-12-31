package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.CartItemCreate;
import com.bookworm.bookstore.dto.CartItemResponse;
import com.bookworm.bookstore.dto.CartItemUpdate;
import com.bookworm.bookstore.dto.CartResponse;
import com.bookworm.bookstore.entity.Book;
import com.bookworm.bookstore.entity.CartItem;
import com.bookworm.bookstore.entity.User;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.BookRepository;
import com.bookworm.bookstore.repository.CartItemRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method works only on the cart of the user whose id is passed in. */
@Service
@Transactional
public class CartService {

    /** {@code created} is true when a new cart line was made (HTTP 201), false when one was increased (200). */
    public record AddResult(CartItemResponse item, boolean created) {
    }

    private final CartItemRepository cartItems;
    private final BookRepository books;
    private final UserRepository users;

    public CartService(CartItemRepository cartItems, BookRepository books, UserRepository users) {
        this.cartItems = cartItems;
        this.books = books;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public CartResponse get(Long userId) {
        return CartResponse.from(cartItems.findByUserIdOrderByIdAsc(userId));
    }

    /**
     * The user row is locked first, so two adds of the same book by the same user run one after the other:
     * the second one finds the line made by the first and adds to it (no duplicate line, no 500).
     */
    public AddResult add(Long userId, CartItemCreate request) {
        User user = users.findForUpdate(userId).orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sign in to continue."));
        Book book = books.findByIdAndActiveTrue(request.bookId()).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "No book with this id."));
        Optional<CartItem> existing = cartItems.findByUserIdAndBookId(userId, book.getId());
        long newQuantity = (existing.isPresent() ? existing.get().getQuantity() : 0L) + request.quantity();
        checkStock(book, newQuantity);
        if (existing.isPresent()) {
            existing.get().setQuantity((int) newQuantity);
            return new AddResult(CartItemResponse.from(existing.get()), false);
        }
        CartItem item = new CartItem();
        item.setUser(user);
        item.setBook(book);
        item.setQuantity((int) newQuantity);
        return new AddResult(CartItemResponse.from(cartItems.save(item)), true);
    }

    public CartItemResponse update(Long userId, Long id, CartItemUpdate request) {
        CartItem item = line(userId, id);
        Book book = item.getBook();
        if (!book.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOK_UNAVAILABLE", "This book is no longer available.");
        }
        checkStock(book, request.quantity());
        item.setQuantity(request.quantity());
        return CartItemResponse.from(item);
    }

    public void delete(Long userId, Long id) {
        cartItems.delete(line(userId, id));
    }

    /** A line of another user is treated as not found. */
    private CartItem line(Long userId, Long id) {
        return cartItems.findByIdAndUserId(id, userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "CART_ITEM_NOT_FOUND", "No cart line with this id."));
    }

    private static void checkStock(Book book, long quantity) {
        if (quantity > book.getStock()) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "Only " + book.getStock() + " copies are in stock.");
        }
    }
}
