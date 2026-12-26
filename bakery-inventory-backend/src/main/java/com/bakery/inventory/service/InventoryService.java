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
     * Batches that still have units, earliest expiry first. Null filters mean any; expiringWithinDays also
     * includes batches that have already expired (0 means today is their last day). Text matches the batch
     * number, product name or supplier name.
     */
    Page<StockBatchResponse> getBatches(Integer productId, Integer expiringWithinDays, String text, Pageable pageable);

    /** Takes everything left of a batch out of stock and records it as damage. */
    InventoryResponse writeOffBatch(Integer batchId);

    /**
     * Deducts a paid order's items from stock, earliest expiry first, and records SALE transactions.
     * Returns false, changing nothing, if the stock is no longer there: the order's hold ran out, or the
     * units it held have expired since.
     */
    boolean sellOrderStock(CustomerOrder order);

    /** Puts a paid-then-cancelled order's items back into the batches they came from and records CANCEL transactions. */
    void restockCancelledOrder(CustomerOrder order);
}
