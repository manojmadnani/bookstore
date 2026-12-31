package com.bookworm.bookstore.dto;

import com.bookworm.bookstore.entity.Role;
import com.bookworm.bookstore.entity.User;
import java.time.Instant;

/** The public view of a user. It has no password and no hash. */
public record UserResponse(Long id, String firstName, String lastName, String email, Role role, int giftPoints,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                user.getRole(), user.getGiftPoints(), user.getCreatedAt());
    }
}
