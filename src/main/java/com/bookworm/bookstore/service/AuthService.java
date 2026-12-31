package com.bookworm.bookstore.service;

import com.bookworm.bookstore.dto.LoginRequest;
import com.bookworm.bookstore.dto.LoginResponse;
import com.bookworm.bookstore.dto.RegisterRequest;
import com.bookworm.bookstore.dto.UserResponse;
import com.bookworm.bookstore.entity.RevokedToken;
import com.bookworm.bookstore.entity.Role;
import com.bookworm.bookstore.entity.User;
import com.bookworm.bookstore.exception.ApiException;
import com.bookworm.bookstore.repository.RevokedTokenRepository;
import com.bookworm.bookstore.repository.UserRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final RevokedTokenRepository revokedTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /** A hash of a random text, made at start-up. It is compared when the email is unknown (see login). */
    private final String unknownUserHash;

    public AuthService(UserRepository users, RevokedTokenRepository revokedTokens,
            PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.revokedTokens = revokedTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Always creates a CUSTOMER with 100 gift points. The role is never read from the request. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.CUSTOMER);
        user.setGiftPoints(100);
        try {
            return UserResponse.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same moment
            throw emailTaken();
        }
    }

    /**
     * An unknown email and a wrong password give the same answer in about the same time: when there is no
     * such user, the password is still checked (against a hash that cannot match), so the slow BCrypt work
     * is done in both cases.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmail(request.email().trim().toLowerCase(Locale.ROOT)).orElse(null);
        boolean passwordMatches = passwordEncoder.matches(request.password(),
                user == null ? unknownUserHash : user.getPasswordHash());
        if (user == null || !passwordMatches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is wrong.");
        }
        return new LoginResponse(jwtService.issue(user), "Bearer", JwtService.EXPIRES_IN_SECONDS,
                UserResponse.from(user));
    }

    /** The token id is kept until the token would have expired anyway. */
    @Transactional
    public void logout(String tokenId, Instant expiresAt) {
        revokedTokens.deleteByExpiresAtBefore(Instant.now());
        if (!revokedTokens.existsById(tokenId)) {
            RevokedToken revoked = new RevokedToken();
            revoked.setTokenId(tokenId);
            revoked.setExpiresAt(expiresAt);
            revokedTokens.save(revoked);
        }
    }

    private ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                "An account with this email already exists.");
    }
}
