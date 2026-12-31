package com.bookworm.bookstore.controller;

import com.bookworm.bookstore.dto.BuyAgainResult;
import com.bookworm.bookstore.dto.OrderCreate;
import com.bookworm.bookstore.dto.OrderPage;
import com.bookworm.bookstore.dto.OrderResponse;
import com.bookworm.bookstore.dto.PaymentRequest;
import com.bookworm.bookstore.dto.PaymentResult;
import com.bookworm.bookstore.service.BuyAgainService;
import com.bookworm.bookstore.service.OrderService;
import com.bookworm.bookstore.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The orders of the signed-in user: create, list, read, pay, cancel and buy again. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final BuyAgainService buyAgainService;

    public OrderController(OrderService orderService, PaymentService paymentService,
            BuyAgainService buyAgainService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.buyAgainService = buyAgainService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OrderCreate request) {
        OrderResponse created = orderService.create(userId(jwt), request);
        return ResponseEntity.created(URI.create("/api/orders/" + created.id())).body(created);
    }

    @GetMapping
    public OrderPage list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orderService.list(userId(jwt), page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id) {
        return orderService.get(userId(jwt), id);
    }

    /** 201 for both a successful and a declined payment, because a payment record is made. */
    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResult pay(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id,
            @Valid @RequestBody PaymentRequest request) {
        return paymentService.pay(userId(jwt), id, request);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id) {
        return paymentService.cancel(userId(jwt), id);
    }

    @PostMapping("/{id}/buy-again")
    public BuyAgainResult buyAgain(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id) {
        return buyAgainService.buyAgain(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
