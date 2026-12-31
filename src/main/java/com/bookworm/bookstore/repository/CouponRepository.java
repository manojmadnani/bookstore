package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.Coupon;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    /** The code is stored in upper case. */
    Optional<Coupon> findByCode(String code);
}
