package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.RevokedToken;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {

    /** A token that has expired is rejected anyway, so its record is not needed any more. */
    void deleteByExpiresAtBefore(Instant time);
}
