package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Payment;
import com.bakery.inventory.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Integer> {
    Optional<Payment> findByOrderId(Integer orderId);

    // These two return only the id, so the caller's first look at the payment is the locked one. Loading the
    // payment first and locking it second would keep the values from before the wait for the lock.
    @Query("SELECT p.id FROM Payment p WHERE p.providerOrderId = :providerOrderId")
    Optional<Integer> findIdByProviderOrderId(@Param("providerOrderId") String providerOrderId);

    @Query("SELECT p.id FROM Payment p WHERE p.providerPaymentId = :providerPaymentId")
    Optional<Integer> findIdByProviderPaymentId(@Param("providerPaymentId") String providerPaymentId);

    List<Payment> findByPaymentStatus(PaymentStatus paymentStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p
            FROM Payment p
            WHERE p.id = :paymentId
            """)
    Optional<Payment> findByIdForUpdate(@Param("paymentId") Integer paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p
            FROM Payment p
            WHERE p.order.id = :orderId
            """)
    Optional<Payment> findByOrderIdForUpdate(@Param("orderId") Integer orderId);
}