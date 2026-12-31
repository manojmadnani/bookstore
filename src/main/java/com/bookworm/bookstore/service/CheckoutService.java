package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.CartItemResponse;
import com.bookworm.bookstore.dto.QuoteRequest;
import com.bookworm.bookstore.dto.QuoteResponse;
import com.bookworm.bookstore.entity.CartItem;
import com.bookworm.bookstore.entity.Coupon;
import com.bookworm.bookstore.entity.User;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.CartItemRepository;
import com.bookworm.bookstore.repository.CouponRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The one place where checkout amounts are calculated. {@code /checkout/quote} and order creation both
 * call {@link #calculate}, so they always agree. Nothing here reads an amount from the client.
 */
@Service
public class CheckoutService {

    /** The result of one calculation, with the cart lines it was made from. */
    public record Calculation(User user, List<CartItem> lines, BigDecimal subtotal, BigDecimal tax,
            BigDecimal deliveryCharge, String couponCode, BigDecimal discount, int pointsUsed, BigDecimal total,
            LocalDate estimatedDeliveryDate) {
    }

    private static final BigDecimal NO_CHARGE = new BigDecimal("0.00");

    private final CartItemRepository cartItems;
    private final UserRepository users;
    private final CouponRepository coupons;
    private final BigDecimal taxRate;

    public CheckoutService(CartItemRepository cartItems, UserRepository users, CouponRepository coupons,
            @Value("${app.tax-rate}") BigDecimal taxRate) {
        this.cartItems = cartItems;
        this.users = users;
        this.coupons = coupons;
        this.taxRate = taxRate;
    }

    @Transactional(readOnly = true)
    public QuoteResponse quote(Long userId, QuoteRequest request) {
        QuoteRequest body = request == null ? new QuoteRequest(null, null) : request;
        Calculation c = calculate(userId, body.couponCode(), body.pointsToUse());
        return new QuoteResponse(c.lines().stream().map(CartItemResponse::from).toList(), c.subtotal(), taxRate,
                c.tax(), c.deliveryCharge(), c.couponCode(), c.discount(), c.pointsUsed(), c.total(),
                c.user().getGiftPoints(), c.estimatedDeliveryDate());
    }

    /**
     * Steps: subtotal, tax on the subtotal, delivery, coupon discount (not more than the amount due),
     * gift points (1 point = 1 rupee, not more than the amount left), total (never below 0).
     */
    @Transactional(readOnly = true)
    public Calculation calculate(Long userId, String couponCode, Integer pointsToUse) {
        User user = users.findById(userId).orElseThrow(
                () -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sign in to continue."));
        List<CartItem> lines = cartItems.findByUserIdOrderByIdAsc(userId);
        if (lines.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "CART_EMPTY", "The cart is empty.");
        }
        for (CartItem line : lines) {
            if (!line.getBook().isActive()) {
                throw new ApiException(HttpStatus.CONFLICT, "BOOK_UNAVAILABLE",
                        "\"" + line.getBook().getTitle() + "\" is no longer available.");
            }
            if (line.getQuantity() > line.getBook().getStock()) {
                throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                        "Only " + line.getBook().getStock() + " copies of \"" + line.getBook().getTitle()
                                + "\" are in stock.");
            }
        }
        Coupon coupon = couponCode == null ? null : validCoupon(couponCode);
        int requestedPoints = pointsToUse == null ? 0 : pointsToUse;
        if (requestedPoints > user.getGiftPoints()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INSUFFICIENT_GIFT_POINTS",
                    "You have only " + user.getGiftPoints() + " gift points.");
        }

        BigDecimal subtotal = lines.stream()
                .map(l -> l.getBook().getPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tax = subtotal.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal due = subtotal.add(tax).add(NO_CHARGE);
        BigDecimal discount = coupon == null ? NO_CHARGE : coupon.getDiscountAmount().min(due).setScale(2);
        BigDecimal afterDiscount = due.subtract(discount);
        int pointsUsed = afterDiscount.setScale(0, RoundingMode.FLOOR)
                .min(BigDecimal.valueOf(requestedPoints)).intValueExact();
        BigDecimal total = afterDiscount.subtract(BigDecimal.valueOf(pointsUsed)).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        LocalDate delivery = lines.stream()
                .map(l -> LocalDate.now().plusDays(l.getBook().getDeliveryDays()))
                .max(LocalDate::compareTo).orElseThrow();
        return new Calculation(user, lines, subtotal, tax, NO_CHARGE, coupon == null ? null : coupon.getCode(),
                discount, pointsUsed, total, delivery);
    }

    /** The code is not case sensitive. Unknown, inactive and expired coupons are all the same error. */
    private Coupon validCoupon(String code) {
        return coupons.findByCode(code.toUpperCase(Locale.ROOT))
                .filter(c -> c.isActive() && c.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COUPON",
                        "This coupon is not valid."));
    }
}
