package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    /** The user row is locked (select ... for update) until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForUpdate(@Param("id") Long id);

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
