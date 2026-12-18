package com.bakery.inventory.repository;

import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Integer> {
    @Query("SELECT o.orderStatus AS status, COUNT(o) AS count FROM CustomerOrder o GROUP BY o.orderStatus")
    List<StatusCount> countByStatus();

    interface StatusCount {
        OrderStatus getStatus();

        long getCount();
    }

    String SEARCH_FILTER = """
            WHERE (:status IS NULL OR o.orderStatus = :status)
              AND (:userId IS NULL OR o.user.id = :userId)
              AND (:includeUnpaid = true OR o.orderStatus <> com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT)
            """;

    // Fetch-joining the payment matters: as the inverse side of a one-to-one it would otherwise be loaded
    // one query per order. Both joins are to-one, so the database can still page the rows.
    @Query(value = "SELECT o FROM CustomerOrder o JOIN FETCH o.user LEFT JOIN FETCH o.payment " + SEARCH_FILTER,
            countQuery = "SELECT COUNT(o) FROM CustomerOrder o " + SEARCH_FILTER)
    Page<CustomerOrder> search(@Param("status") OrderStatus status,
                               @Param("userId") Integer userId,
                               @Param("includeUnpaid") boolean includeUnpaid,
                               Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o
            FROM CustomerOrder o
            WHERE o.id = :orderId
            """)
    Optional<CustomerOrder> findByIdForUpdate(@Param("orderId") Integer orderId);
}