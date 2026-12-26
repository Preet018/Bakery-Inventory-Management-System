package com.bakery.inventory.repository;

import com.bakery.inventory.entity.OrderItem;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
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
    List<HeldQuantity> sumHeldQuantities(@Param("productIds") Collection<Integer> productIds, @Param("now") Instant now);

    /** Units and revenue per product over the same orders as CustomerOrderRepository.findSales, most units first. */
    @Query("""
            SELECT p.id AS productId, p.name AS productName, SUM(oi.quantity) AS units, SUM(oi.subtotal) AS revenue
            FROM OrderItem oi
            JOIN oi.product p
            WHERE oi.order.payment.paymentStatus = com.bakery.inventory.entity.PaymentStatus.PAID
              AND oi.order.createdAt >= :from
              AND oi.order.createdAt < :to
            GROUP BY p.id, p.name
            ORDER BY SUM(oi.quantity) DESC, SUM(oi.subtotal) DESC, p.id ASC
            """)
    List<ProductSales> findBestSellers(@Param("from") Instant from, @Param("to") Instant to, Limit limit);

    interface ProductSales {
        Integer getProductId();

        String getProductName();

        long getUnits();

        BigDecimal getRevenue();
    }

    interface HeldQuantity {
        Integer getProductId();

        Long getQuantity();
    }
}
