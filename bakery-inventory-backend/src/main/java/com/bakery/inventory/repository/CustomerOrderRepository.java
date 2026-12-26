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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Integer> {
    @Query("SELECT o.orderStatus AS status, COUNT(o) AS count FROM CustomerOrder o GROUP BY o.orderStatus")
    List<StatusCount> countByStatus();

    /** When each order was placed and what it brought in, for orders whose payment is kept (not refunded). */
    @Query("""
            SELECT o.createdAt AS createdAt, o.totalAmount AS amount
            FROM CustomerOrder o
            WHERE o.payment.paymentStatus = com.bakery.inventory.entity.PaymentStatus.PAID
              AND o.createdAt >= :from
              AND o.createdAt < :to
            """)
    List<Sale> findSales(@Param("from") Instant from, @Param("to") Instant to);

    interface Sale {
        Instant getCreatedAt();

        BigDecimal getAmount();
    }

    interface StatusCount {
        OrderStatus getStatus();

        long getCount();
    }

    /**
     * Free text matches the order number, customer, phone, delivery address or a product in the order.
     * Every caller passes the statuses it wants, all of them for "any", because an empty or null list
     * cannot be bound to IN.
     */
    String TEXT_FILTER = """
              AND (:text IS NULL
                   OR o.id = :textId
                   OR LOWER(o.user.username) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR o.contact LIKE CONCAT('%', :text, '%')
                   OR LOWER(o.deliveryAddress) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(o.deliveryLandmark) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(o.deliveryCity) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(o.deliveryState) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR EXISTS (SELECT 1 FROM OrderItem oi
                              WHERE oi.order = o AND LOWER(oi.product.name) LIKE LOWER(CONCAT('%', :text, '%'))))
            """;

    String SEARCH_FILTER = """
            WHERE o.orderStatus IN :statuses
              AND (:userId IS NULL OR o.user.id = :userId)
              AND (:includeUnpaid = true OR o.orderStatus <> com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT)
            """ + TEXT_FILTER;

    /** Orders per status for the same text search, so the back office's status tabs count what the search finds. */
    @Query("SELECT o.orderStatus AS status, COUNT(o) AS count FROM CustomerOrder o WHERE 1 = 1 "
            + TEXT_FILTER + " GROUP BY o.orderStatus")
    List<StatusCount> countByStatusMatching(@Param("text") String text, @Param("textId") Integer textId);

    // Fetch-joining the payment matters: as the inverse side of a one-to-one it would otherwise be loaded
    // one query per order. Both joins are to-one, so the database can still page the rows.
    @Query(value = "SELECT o FROM CustomerOrder o JOIN FETCH o.user LEFT JOIN FETCH o.payment " + SEARCH_FILTER,
            countQuery = "SELECT COUNT(o) FROM CustomerOrder o " + SEARCH_FILTER)
    Page<CustomerOrder> search(@Param("statuses") Collection<OrderStatus> statuses,
                               @Param("userId") Integer userId,
                               @Param("includeUnpaid") boolean includeUnpaid,
                               @Param("text") String text,
                               @Param("textId") Integer textId,
                               Pageable pageable);

    @Query("SELECT o FROM CustomerOrder o JOIN FETCH o.user LEFT JOIN FETCH o.payment WHERE o.id = :orderId")
    Optional<CustomerOrder> findWithUserAndPaymentById(@Param("orderId") Integer orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o
            FROM CustomerOrder o
            WHERE o.id = :orderId
            """)
    Optional<CustomerOrder> findByIdForUpdate(@Param("orderId") Integer orderId);
}