package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.service.InventoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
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

    @GetMapping
    public ResponseEntity<PagedModel<InventoryResponse>> getAllInventory(@PageableDefault(sort = "id") Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                inventoryService.getAllInventory(Paging.allowSortBy(pageable, INVENTORY_SORTS))
        ));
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