package com.bakery.inventory.repository;

import com.bakery.inventory.entity.StockBatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface StockBatchRepository extends JpaRepository<StockBatch, Integer> {

    /** Selling order: earliest expiry first, batches without a date last. */
    String EARLIEST_EXPIRY_FIRST = " ORDER BY b.expiresOn ASC NULLS LAST, b.id ASC";

    /** A product's batches that still have units, in selling order. Lock the inventory row first. */
    @Query("SELECT b FROM StockBatch b WHERE b.inventory.id = :inventoryId AND b.quantity > 0" + EARLIEST_EXPIRY_FIRST)
    List<StockBatch> findInStock(@Param("inventoryId") Integer inventoryId);

    /** The batch for stock nobody knows the origin of, such as the opening batch V9 created. */
    Optional<StockBatch> findFirstByInventoryIdAndExpiresOnIsNullAndSupplierIsNullAndUnitCostIsNullOrderById(Integer inventoryId);

    // Only the id is read: the batch itself must not be loaded before its inventory row is locked.
    @Query("SELECT b.inventory.product.id FROM StockBatch b WHERE b.id = :batchId")
    Optional<Integer> findProductId(@Param("batchId") Integer batchId);

    /** Units of each product still on the shelf but past their expiry date. */
    @Query("""
            SELECT b.inventory.product.id AS productId, SUM(b.quantity) AS quantity
            FROM StockBatch b
            WHERE b.expiresOn < :today
              AND b.quantity > 0
              AND b.inventory.product.id IN :productIds
            GROUP BY b.inventory.product.id
            """)
    List<ExpiredQuantity> sumExpiredQuantities(@Param("productIds") Collection<Integer> productIds, @Param("today") LocalDate today);

    interface ExpiredQuantity {
        Integer getProductId();

        Long getQuantity();
    }

    /** Units in stock that have expired, and those whose last day is no later than {@code until}. */
    @Query("""
            SELECT COALESCE(SUM(CASE WHEN b.expiresOn < :today THEN b.quantity ELSE 0 END), 0) AS expiredUnits,
                   COALESCE(SUM(CASE WHEN b.expiresOn >= :today THEN b.quantity ELSE 0 END), 0) AS expiringUnits
            FROM StockBatch b
            WHERE b.quantity > 0
              AND b.expiresOn <= :until
            """)
    UnitsAtRisk sumUnitsAtRisk(@Param("today") LocalDate today, @Param("until") LocalDate until);

    interface UnitsAtRisk {
        long getExpiredUnits();

        long getExpiringUnits();
    }

    String IN_STOCK_MATCHING = """
             WHERE b.quantity > 0
               AND (:productId IS NULL OR p.id = :productId)
               AND (:expiresBy IS NULL OR b.expiresOn <= :expiresBy)
               AND (:text IS NULL
                    OR b.id = :textId
                    OR LOWER(p.name) LIKE LOWER(CONCAT('%', :text, '%'))
                    OR LOWER(s.name) LIKE LOWER(CONCAT('%', :text, '%')))
            """;

    /** Batches with units left; null filters mean any. expiresBy includes batches that have already expired;
     * text matches the batch number, product name or supplier name. */
    @Query(value = "SELECT b FROM StockBatch b JOIN FETCH b.inventory i JOIN FETCH i.product p LEFT JOIN FETCH b.supplier s"
            + IN_STOCK_MATCHING + EARLIEST_EXPIRY_FIRST,
            countQuery = "SELECT COUNT(b) FROM StockBatch b JOIN b.inventory i JOIN i.product p LEFT JOIN b.supplier s" + IN_STOCK_MATCHING)
    Page<StockBatch> search(@Param("productId") Integer productId, @Param("expiresBy") LocalDate expiresBy,
                            @Param("text") String text, @Param("textId") Integer textId, Pageable pageable);
}
