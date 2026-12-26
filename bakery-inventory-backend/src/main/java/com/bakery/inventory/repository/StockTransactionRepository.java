package com.bakery.inventory.repository;

import com.bakery.inventory.entity.StockTransaction;
import com.bakery.inventory.entity.StockTransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Repository
public interface StockTransactionRepository extends JpaRepository<StockTransaction, Integer> {
    @EntityGraph(attributePaths = "batch")
    List<StockTransaction> findByOrderIdAndType(Integer orderId, StockTransactionType type);

    /** Units damaged or written off per product, priced at what their batch cost; costliest first. */
    @Query("""
            SELECT p.id AS productId,
                   p.name AS productName,
                   SUM(-t.quantity) AS units,
                   SUM(CASE WHEN b.unitCost IS NULL THEN -t.quantity ELSE 0 END) AS unitsWithoutCost,
                   SUM(-t.quantity * COALESCE(b.unitCost, 0)) AS cost
            FROM StockTransaction t
            JOIN t.inventory.product p
            LEFT JOIN t.batch b
            WHERE t.type = com.bakery.inventory.entity.StockTransactionType.DAMAGE
              AND t.createdAt >= :from
              AND t.createdAt < :to
            GROUP BY p.id, p.name
            ORDER BY SUM(-t.quantity * COALESCE(b.unitCost, 0)) DESC, SUM(-t.quantity) DESC, p.id ASC
            """)
    List<ProductWaste> findWaste(@Param("from") Instant from, @Param("to") Instant to);

    interface ProductWaste {
        Integer getProductId();

        String getProductName();

        long getUnits();

        long getUnitsWithoutCost();

        BigDecimal getCost();
    }

    // Each response names its product, so the product is fetched with the transaction instead of once per row.
    @EntityGraph(attributePaths = "inventory.product")
    @Query("""
            SELECT t
            FROM StockTransaction t
            WHERE (:productId IS NULL OR t.inventory.product.id = :productId)
              AND (:categoryId IS NULL OR t.inventory.product.category.id = :categoryId)
              AND (:orderId IS NULL OR t.order.id = :orderId)
              AND (:type IS NULL OR t.type = :type)
              AND (:from IS NULL OR t.createdAt >= :from)
              AND (:to IS NULL OR t.createdAt < :to)
              AND (:text IS NULL
                   OR t.id = :textId
                   OR LOWER(t.inventory.product.name) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(t.reason) LIKE LOWER(CONCAT('%', :text, '%'))
                   OR LOWER(t.changedBy) LIKE LOWER(CONCAT('%', :text, '%')))
            """)
    Page<StockTransaction> search(@Param("productId") Integer productId,
                                  @Param("categoryId") Integer categoryId,
                                  @Param("orderId") Integer orderId,
                                  @Param("type") StockTransactionType type,
                                  @Param("from") Instant from,
                                  @Param("to") Instant to,
                                  @Param("text") String text,
                                  @Param("textId") Integer textId,
                                  Pageable pageable);
}
