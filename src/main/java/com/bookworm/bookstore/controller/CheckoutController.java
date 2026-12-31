package com.bookworm.bookstore.controller;

import com.bookworm.bookstore.dto.QuoteRequest;
import com.bookworm.bookstore.dto.QuoteResponse;
import com.bookworm.bookstore.service.CheckoutService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkout")
public class CheckoutController {

    private final CheckoutService checkoutService;

    public CheckoutController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    /** Changes nothing. The body is optional. */
    @PostMapping("/quote")
    public QuoteResponse quote(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody(required = false) QuoteRequest request) {
        return checkoutService.quote(Long.valueOf(jwt.getSubject()), request);
    }
}
