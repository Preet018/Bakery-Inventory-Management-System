package com.bakery.inventory.repository;

import com.bakery.inventory.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Integer> {
    List<OrderItem> findByOrderId(Integer orderId);

    @Query("SELECT oi FROM OrderItem oi JOIN FETCH oi.product WHERE oi.order.id IN :orderIds")
    List<OrderItem> findWithProductByOrderIdIn(@Param("orderIds") Collection<Integer> orderIds);

    /** Units of each product held by unpaid orders that have not expired yet. */
    @Query("""
            SELECT oi.product.id AS productId, SUM(oi.quantity) AS quantity
            FROM OrderItem oi
            WHERE oi.order.orderStatus = com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT
              AND oi.order.expiresAt > :now
              AND oi.product.id IN :productIds
            GROUP BY oi.product.id
            """)
    List<HeldQuantity> sumHeldQuantities(@Param("productIds") Collection<Integer> productIds, @Param("now") LocalDateTime now);

    interface HeldQuantity {
        Integer getProductId();

        Long getQuantity();
    }
}
