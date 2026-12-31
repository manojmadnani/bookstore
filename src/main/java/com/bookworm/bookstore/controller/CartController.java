package com.bookworm.bookstore.controller;

import com.bookworm.bookstore.dto.CartItemCreate;
import com.bookworm.bookstore.dto.CartItemResponse;
import com.bookworm.bookstore.dto.CartItemUpdate;
import com.bookworm.bookstore.dto.CartResponse;
import com.bookworm.bookstore.service.CartService;
import com.bookworm.bookstore.service.CartService.AddResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The cart of the signed-in user. */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse get(@AuthenticationPrincipal Jwt jwt) {
        return cartService.get(userId(jwt));
    }

    @PostMapping("/items")
    public ResponseEntity<CartItemResponse> add(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CartItemCreate request) {
        AddResult result = cartService.add(userId(jwt), request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.item());
    }

    @PutMapping("/items/{id}")
    public CartItemResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id,
            @Valid @RequestBody CartItemUpdate request) {
        return cartService.update(userId(jwt), id, request);
    }

    @DeleteMapping("/items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable @Min(1) Long id) {
        cartService.delete(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
