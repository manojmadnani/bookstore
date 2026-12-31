package com.bookworm.bookstore.repository;

import com.bookworm.bookstore.entity.Payment;
import com.bookworm.bookstore.entity.PaymentStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderIdAndStatus(Long orderId, PaymentStatus status);
}
