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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, Integer> {
    Optional<Inventory> findByProductId(Integer productId);

    List<Inventory> findByProductIdIn(Collection<Integer> productIds);

    /** Units still buyable: quantity minus expired units and units held by unexpired unpaid orders
     * (same rule as StockHolds.available). */
    String AVAILABLE = """
            i.quantity - COALESCE((
                SELECT SUM(b.quantity)
                FROM StockBatch b
                WHERE b.inventory = i
                  AND b.expiresOn < :today
            ), 0) - COALESCE((
                SELECT SUM(oi.quantity)
                FROM OrderItem oi
                WHERE oi.product = i.product
                  AND oi.order.orderStatus = com.bakery.inventory.entity.OrderStatus.PENDING_PAYMENT
                  AND oi.order.expiresAt > :now
            ), 0)""";

    // Rows are listed with their product and category, so both are fetched in the same query.
    String WITH_PRODUCT = "SELECT i FROM Inventory i JOIN FETCH i.product p JOIN FETCH p.category c ";
    String COUNT_WITH_PRODUCT = "SELECT COUNT(i) FROM Inventory i JOIN i.product p JOIN p.category c ";

    @Query(value = WITH_PRODUCT + "WHERE " + AVAILABLE + " <= i.minimumStock",
            countQuery = COUNT_WITH_PRODUCT + "WHERE " + AVAILABLE + " <= i.minimumStock")
    Page<Inventory> findLowStock(@Param("now") Instant now, @Param("today") LocalDate today, Pageable pageable);

    @Query(value = WITH_PRODUCT + "WHERE " + AVAILABLE + " <= 0",
            countQuery = COUNT_WITH_PRODUCT + "WHERE " + AVAILABLE + " <= 0")
    Page<Inventory> findOutOfStock(@Param("now") Instant now, @Param("today") LocalDate today, Pageable pageable);

    /** Category and text (product number, product name or category name); null means any. */
    String MATCHING = """
            WHERE (:categoryId IS NULL OR c.id = :categoryId)
              AND (:text IS NULL
                   OR p.id = :textId
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(c.name) LIKE LOWER(CONCAT('%', :text, '%')))
            """;

    /** Same bands as StockLevel; a null level means any. */
    String AT_LEVEL = " AND (:level IS NULL"
            + " OR (:level = 'OUT' AND " + AVAILABLE + " <= 0)"
            + " OR (:level = 'LOW' AND " + AVAILABLE + " > 0 AND " + AVAILABLE + " <= i.minimumStock)"
            + " OR (:level = 'OK' AND " + AVAILABLE + " > i.minimumStock))";

    @Query(value = WITH_PRODUCT + MATCHING + AT_LEVEL,
            countQuery = COUNT_WITH_PRODUCT + MATCHING + AT_LEVEL)
    Page<Inventory> search(@Param("categoryId") Integer categoryId,
                           @Param("text") String text,
                           @Param("textId") Integer textId,
                           @Param("level") String level,
                           @Param("now") Instant now,
                           @Param("today") LocalDate today,
                           Pageable pageable);

    /** One row of numbers per matching product, totalled by the caller. */
    @Query("SELECT i.quantity AS quantity, i.minimumStock AS minimumStock, " + AVAILABLE + " AS available "
            + "FROM Inventory i JOIN i.product p JOIN p.category c " + MATCHING)
    List<StockFigures> stockFigures(@Param("categoryId") Integer categoryId,
                                    @Param("text") String text,
                                    @Param("textId") Integer textId,
                                    @Param("now") Instant now,
                                    @Param("today") LocalDate today);

    interface StockFigures {
        int getQuantity();

        int getMinimumStock();

        int getAvailable();
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i
            FROM Inventory i
            WHERE i.product.id = :productId
            """)
    Optional<Inventory> findByProductIdForUpdate(@Param("productId") Integer productId);
}
