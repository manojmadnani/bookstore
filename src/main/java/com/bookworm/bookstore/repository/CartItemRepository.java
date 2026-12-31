package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.CartItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    List<CartItem> findByUserIdOrderByIdAsc(Long userId);

    Optional<CartItem> findByIdAndUserId(Long id, Long userId);

    Optional<CartItem> findByUserIdAndBookId(Long userId, Long bookId);

    @Modifying(flushAutomatically = true)
    @Query("delete from CartItem c where c.user.id = :userId")
    int deleteAllByUser(@Param("userId") Long userId);
}
