package com.bakery.inventory.repository;

import com.bakery.inventory.entity.StockTransaction;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockTransactionRepository extends JpaRepository<StockTransaction, Integer> {
    // Each response names its product, so the product is fetched with the transaction instead of once per row.
    @Override
    @EntityGraph(attributePaths = "inventory.product")
    List<StockTransaction> findAll();

    @EntityGraph(attributePaths = "inventory.product")
    List<StockTransaction> findByInventoryProductId(Integer productId);

    @EntityGraph(attributePaths = "inventory.product")
    List<StockTransaction> findByInventoryProductCategoryId(Integer categoryId);

    @EntityGraph(attributePaths = "inventory.product")
    List<StockTransaction> findByOrderId(Integer orderId);
}