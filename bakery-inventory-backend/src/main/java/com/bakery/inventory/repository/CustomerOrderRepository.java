package com.bakery.inventory.repository;

import com.bakery.inventory.entity.CustomerOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Integer> {
    // Fetch-joining the payment matters: as the inverse side of a one-to-one it would otherwise be loaded one query per order.
    @Query("""
            SELECT o
            FROM CustomerOrder o
            JOIN FETCH o.user
            LEFT JOIN FETCH o.payment
            ORDER BY o.createdAt DESC
            """)
    List<CustomerOrder> findAllWithUserAndPayment();

    @Query("""
            SELECT o
            FROM CustomerOrder o
            JOIN FETCH o.user
            LEFT JOIN FETCH o.payment
            WHERE o.user.id = :userId
              AND (:includeUnpaid = true OR o.orderStatus <> com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT)
            ORDER BY o.createdAt DESC
            """)
    List<CustomerOrder> findByUserIdWithUserAndPayment(@Param("userId") Integer userId, @Param("includeUnpaid") boolean includeUnpaid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o
            FROM CustomerOrder o
            WHERE o.id = :orderId
            """)
    Optional<CustomerOrder> findByIdForUpdate(@Param("orderId") Integer orderId);
}