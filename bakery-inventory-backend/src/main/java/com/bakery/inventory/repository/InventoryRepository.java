package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, Integer> {
    Optional<Inventory> findByProductId(Integer productId);

    List<Inventory> findByProductIdIn(Collection<Integer> productIds);

    // Available = quantity minus units held by unexpired unpaid orders (same rule as StockHolds).
    @Query("""
            SELECT i
            FROM Inventory i
            WHERE i.quantity - COALESCE((
                    SELECT SUM(oi.quantity)
                    FROM OrderItem oi
                    WHERE oi.product = i.product
                      AND oi.order.orderStatus = com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT
                      AND oi.order.expiresAt > :now
                  ), 0) <= i.minimumStock
            """)
    List<Inventory> findLowStock(@Param("now") LocalDateTime now);

    @Query("""
            SELECT i
            FROM Inventory i
            WHERE i.quantity - COALESCE((
                    SELECT SUM(oi.quantity)
                    FROM OrderItem oi
                    WHERE oi.product = i.product
                      AND oi.order.orderStatus = com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT
                      AND oi.order.expiresAt > :now
                  ), 0) <= 0
            """)
    List<Inventory> findOutOfStock(@Param("now") LocalDateTime now);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i
            FROM Inventory i
            WHERE i.product.id = :productId
            """)
    Optional<Inventory> findByProductIdForUpdate(@Param("productId") Integer productId);
}