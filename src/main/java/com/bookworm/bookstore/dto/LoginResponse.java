package com.bookworm.bookstore.dto;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
}
