package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.service.InventoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Access.Staff
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Validated
public class InventoryController {
    private static final String[] INVENTORY_SORTS = {"id", "quantity", "minimumStock"};

    private final InventoryService inventoryService;

    /** All filters optional: ?categoryId=2&q=croissant&stock=LOW (stock is OUT, LOW or OK; LOW leaves out OUT). */
    @GetMapping
    public ResponseEntity<PagedModel<InventoryResponse>> searchInventory(
            @RequestParam(required = false) @Positive(message = "Category ID must be positive") Integer categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) StockLevel stock,
            @PageableDefault(sort = "id") Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                inventoryService.searchInventory(categoryId, q, stock, Paging.allowSortBy(pageable, INVENTORY_SORTS))
        ));
    }

    /** Counts and unit totals over everything matching the same categoryId and q, for the KPI cards and tabs. */
    @GetMapping("/summary")
    public ResponseEntity<InventorySummaryResponse> summarizeInventory(
            @RequestParam(required = false) @Positive(message = "Category ID must be positive") Integer categoryId,
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(inventoryService.summarizeInventory(categoryId, q));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<InventoryResponse> getInventoryByProductId(@Positive(message = "Product ID must be positive") @PathVariable Integer productId) {
        return ResponseEntity.ok(
                inventoryService.getInventoryByProductId(productId)
        );
    }

    @GetMapping("/low-stock")
    public ResponseEntity<PagedModel<InventoryResponse>> getLowStockProducts(@PageableDefault(sort = "id") Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                inventoryService.getLowStockProducts(Paging.allowSortBy(pageable, INVENTORY_SORTS))
        ));
    }

    @GetMapping("/out-of-stock")
    public ResponseEntity<PagedModel<InventoryResponse>> getOutOfStockProducts(@PageableDefault(sort = "id") Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                inventoryService.getOutOfStockProducts(Paging.allowSortBy(pageable, INVENTORY_SORTS))
        ));
    }

    /**
     * Batches with units left, earliest expiry first: ?productId=3 for one product, ?expiringWithin=3 for those
     * expiring in the next 3 days or already expired, ?q= for a batch number, product or supplier name.
     */
    @GetMapping("/batches")
    public ResponseEntity<PagedModel<StockBatchResponse>> getBatches(
            @RequestParam(required = false) @Positive(message = "Product ID must be positive") Integer productId,
            @RequestParam(required = false)
            @PositiveOrZero(message = "expiringWithin cannot be negative")
            @Max(value = 365, message = "expiringWithin cannot be more than 365 days") Integer expiringWithin,
            @RequestParam(required = false) String q,
            @PageableDefault Pageable pageable) {
        // Always in selling order, so the client can't choose another.
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return ResponseEntity.ok(new PagedModel<>(inventoryService.getBatches(productId, expiringWithin, q, page)));
    }

    /** Takes everything left of the batch out of stock, recorded as damage. */
    @PostMapping("/batches/{batchId}/write-off")
    public ResponseEntity<InventoryResponse> writeOffBatch(@Positive(message = "Batch ID must be positive") @PathVariable Integer batchId) {
        return ResponseEntity.ok(inventoryService.writeOffBatch(batchId));
    }

    @PostMapping("/{productId}/purchase")
    public ResponseEntity<InventoryResponse> purchaseStock(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Valid @RequestBody StockPurchaseRequest request) {
        return ResponseEntity.ok(
                inventoryService.purchaseStock(
                        productId,
                        request
                )
        );
    }

    @PostMapping("/{productId}/return")
    public ResponseEntity<InventoryResponse> returnStock(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Valid @RequestBody SupplierReturnRequest request) {
        return ResponseEntity.ok(
                inventoryService.returnStock(
                        productId,
                        request
                )
        );
    }

    @PostMapping("/{productId}/adjust")
    public ResponseEntity<InventoryResponse> adjustStock(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.ok(
                inventoryService.adjustStock(
                        productId,
                        request
                )
        );
    }

    @PostMapping("/{productId}/damage")
    public ResponseEntity<InventoryResponse> recordDamage(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Valid @RequestBody StockDamageRequest request) {
        return ResponseEntity.ok(
                inventoryService.recordDamage(
                        productId,
                        request
                )
        );
    }

    @PatchMapping("/{productId}/minimum-stock")
    public ResponseEntity<InventoryResponse> updateMinimumStock(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Valid @RequestBody MinimumStockUpdateRequest request) {
        return ResponseEntity.ok(
                inventoryService.updateMinimumStock(
                        productId,
                        request
                )
        );
    }
}