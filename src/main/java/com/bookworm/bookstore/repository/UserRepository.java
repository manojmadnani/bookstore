package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Conditional update: the points never go below zero. Returns 1, or 0 if the user has too few points. */
    @Modifying(flushAutomatically = true)
    @Query("update User u set u.giftPoints = u.giftPoints - :points where u.id = :id and u.giftPoints >= :points")
    int useGiftPoints(@Param("id") Long id, @Param("points") int points);

    @Modifying(flushAutomatically = true)
    @Query("update User u set u.giftPoints = u.giftPoints + :points where u.id = :id")
    int returnGiftPoints(@Param("id") Long id, @Param("points") int points);
}
