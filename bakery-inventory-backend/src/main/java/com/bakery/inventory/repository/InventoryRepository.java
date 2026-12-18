package com.bakery.inventory.repository;

import com.bakery.inventory.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /** Units still buyable: quantity minus units held by unexpired unpaid orders (same rule as StockHolds). */
    String AVAILABLE = """
            i.quantity - COALESCE((
                SELECT SUM(oi.quantity)
                FROM OrderItem oi
                WHERE oi.product = i.product
                  AND oi.order.orderStatus = com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT
                  AND oi.order.expiresAt > :now
            ), 0)""";

    @Query(value = "SELECT i FROM Inventory i WHERE " + AVAILABLE + " <= i.minimumStock",
            countQuery = "SELECT COUNT(i) FROM Inventory i WHERE " + AVAILABLE + " <= i.minimumStock")
    Page<Inventory> findLowStock(@Param("now") LocalDateTime now, Pageable pageable);

    @Query(value = "SELECT i FROM Inventory i WHERE " + AVAILABLE + " <= 0",
            countQuery = "SELECT COUNT(i) FROM Inventory i WHERE " + AVAILABLE + " <= 0")
    Page<Inventory> findOutOfStock(@Param("now") LocalDateTime now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i
            FROM Inventory i
            WHERE i.product.id = :productId
            """)
    Optional<Inventory> findByProductIdForUpdate(@Param("productId") Integer productId);
}
