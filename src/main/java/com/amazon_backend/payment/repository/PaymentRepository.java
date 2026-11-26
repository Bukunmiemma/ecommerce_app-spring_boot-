package com.amazon_backend.payment.repository;
import com.amazon_backend.order.entity.OrderStatus;
import com.amazon_backend.payment.entity.Payment;
import com.amazon_backend.payment.entity.PaymentStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByReference(String reference);

    // Duplicate request protection
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findByOrderId(Long orderId);

    // Lock payment record when processing payment state changes
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.reference = :reference")
    Optional<Payment> findByReferenceForUpdate(
            @Param("reference") String reference
    );

    // Lock payment record when initializing or retrying payment
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.order.id = :orderId")
    Optional<Payment> findByOrderIdForUpdate(
            @Param("orderId") Long orderId
    );

    @Query("""
    SELECT p FROM Payment p
    JOIN FETCH p.order o
    WHERE p.status = :paymentStatus
    AND o.status = :orderStatus
    AND o.paymentStatus = :orderPaymentStatus
    AND o.paymentExpiresAt < :now
    AND (
        p.nextVerificationAt IS NULL
        OR p.nextVerificationAt <= :now
    )
    ORDER BY p.nextVerificationAt ASC, p.paymentId ASC
""")
    List<Payment> findPaymentsDueForVerification(
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("orderStatus") OrderStatus orderStatus,
            @Param("orderPaymentStatus")
            com.amazon_backend.order.entity.PaymentStatus orderPaymentStatus,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );
}