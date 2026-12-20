package com.bakery.inventory.service;

import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.entity.CustomerOrder;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface InventoryService {
    InventoryResponse getInventoryByProductId(Integer productId);

    Page<InventoryResponse> getAllInventory(Pageable pageable);

    /** Null filters mean any; text matches the product number, product name or category name. */
    Page<InventoryResponse> searchInventory(Integer categoryId, String text, StockLevel level, Pageable pageable);

    InventorySummaryResponse summarizeInventory(Integer categoryId, String text);

    InventoryResponse purchaseStock(Integer productId, StockPurchaseRequest request);

    InventoryResponse returnStock(Integer productId, SupplierReturnRequest request);

    InventoryResponse adjustStock(Integer productId, StockAdjustmentRequest request);

    InventoryResponse updateMinimumStock(Integer productId, MinimumStockUpdateRequest request);

    Page<InventoryResponse> getLowStockProducts(Pageable pageable);

    Page<InventoryResponse> getOutOfStockProducts(Pageable pageable);

    InventoryResponse recordDamage(Integer productId, StockDamageRequest request);

    /**
     * Deducts a paid order's items from stock and records SALE transactions.
     * Returns false, changing nothing, if the order's hold expired and the stock is no longer there.
     */
    boolean sellOrderStock(CustomerOrder order);

    /** Puts a paid-then-cancelled order's items back into stock and records CANCEL transactions. */
    void restockCancelledOrder(CustomerOrder order);
}
