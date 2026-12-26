package com.bakery.inventory.service;

import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.Inventory;
import com.bakery.inventory.entity.OrderItem;
import com.bakery.inventory.entity.StockTransaction;
import com.bakery.inventory.entity.StockTransactionType;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.OrderItemRepository;
import com.bakery.inventory.repository.StockTransactionRepository;
import com.bakery.inventory.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {
    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final OrderItemRepository orderItemRepository;
    private final StockHolds stockHolds;
    private final Clock clock;


    @Override
    @Transactional(readOnly = true)
    public InventoryResponse getInventoryByProductId(Integer productId) {
        Inventory inventory = getInventory(productId);

        return mapToResponse(inventory, stockHolds.held(productId));
    }

    @Override
    public Page<InventoryResponse> getAllInventory(Pageable pageable) {
        return searchInventory(null, null, null, pageable);
    }

    @Override
    public Page<InventoryResponse> searchInventory(Integer categoryId, String text, StockLevel level, Pageable pageable) {
        return mapPage(inventoryRepository.search(
                categoryId,
                SearchText.text(text),
                SearchText.id(text),
                level == null ? null : level.name(),
                clock.instant(),
                pageable
        ));
    }

    @Override
    public InventorySummaryResponse summarizeInventory(Integer categoryId, String text) {
        long items = 0, out = 0, low = 0, totalUnits = 0, availableUnits = 0;

        for (InventoryRepository.StockFigures row : inventoryRepository.stockFigures(
                categoryId, SearchText.text(text), SearchText.id(text), clock.instant())) {
            int available = Math.max(0, row.getAvailable());
            items++;
            totalUnits += row.getQuantity();
            availableUnits += available;
            if (available <= 0) {
                out++;
            } else if (available <= row.getMinimumStock()) {
                low++;
            }
        }

        return new InventorySummaryResponse(items, out, low, items - out - low, totalUnits, availableUnits);
    }

    @Override
    @Transactional
    public InventoryResponse purchaseStock(Integer productId, StockPurchaseRequest request) {
        return updateInventory(
                productId,
                request.getQuantity(),
                StockTransactionType.PURCHASE,
                request.getReason()
        );
    }

    @Override
    @Transactional
    public InventoryResponse returnStock(Integer productId, SupplierReturnRequest request) {
        return updateInventory(
                productId,
                -request.getQuantity(),
                StockTransactionType.SUPPLIER_RETURN,
                request.getReason()
        );
    }

    @Override
    @Transactional
    public InventoryResponse adjustStock(Integer productId, StockAdjustmentRequest request) {
        Integer targetQuantity = request.getTargetQuantity();

        Inventory inventory = lockInventory(productId);

        if (targetQuantity < stockHolds.held(productId)) {
            throw new BusinessRuleException(
                    "Adjusted stock cannot be less than stock held by unpaid orders for product id: "
                            + productId
            );
        }

        int adjustment = targetQuantity - inventory.getQuantity();

        return updateInventory(
                productId,
                adjustment,
                StockTransactionType.ADJUSTMENT,
                request.getReason()
        );
    }

    @Override
    @Transactional
    public InventoryResponse updateMinimumStock(Integer productId, MinimumStockUpdateRequest request) {
        Inventory inventory = getInventory(productId);

        inventory.setMinimumStock(request.getMinimumStock());

        Inventory updatedInventory = inventoryRepository.save(inventory);

        return mapToResponse(updatedInventory, stockHolds.held(productId));
    }

    @Override
    public Page<InventoryResponse> getLowStockProducts(Pageable pageable) {
        return mapPage(inventoryRepository.findLowStock(clock.instant(), pageable));
    }

    @Override
    public Page<InventoryResponse> getOutOfStockProducts(Pageable pageable) {
        return mapPage(inventoryRepository.findOutOfStock(clock.instant(), pageable));
    }

    @Override
    @Transactional
    public InventoryResponse recordDamage(Integer productId, StockDamageRequest request) {
        return updateInventory(
                productId,
                -request.getQuantity(),
                StockTransactionType.DAMAGE,
                request.getReason()
        );
    }

    @Override
    @Transactional
    public boolean sellOrderStock(CustomerOrder order) {
        Map<OrderItem, Inventory> lockedItems = lockOrderItems(order);

        boolean holdExpired = order.getExpiresAt() == null || !order.getExpiresAt().isAfter(clock.instant());

        // A live hold is already counted against every other checkout, so the units are still there;
        // an expired hold is not, so the units must still be free of everyone else's holds.
        Map<Integer, Integer> held = holdExpired
                ? stockHolds.heldByProduct(lockedItems.keySet().stream().map(item -> item.getProduct().getId()).toList())
                : Map.of();

        for (Map.Entry<OrderItem, Inventory> entry : lockedItems.entrySet()) {
            int stillFree = StockHolds.available(entry.getValue(), held.getOrDefault(entry.getKey().getProduct().getId(), 0));

            if (entry.getKey().getQuantity() > stillFree) {
                return false;
            }
        }

        // The buyer, not the signed-in user: Razorpay's webhook can confirm a payment with nobody signed in.
        String buyer = order.getUser().getUsername();

        lockedItems.forEach((item, inventory) -> moveStock(
                inventory,
                -item.getQuantity(),
                StockTransactionType.SALE,
                "Customer order payment confirmed",
                order,
                buyer
        ));

        return true;
    }

    @Override
    @Transactional
    public void restockCancelledOrder(CustomerOrder order) {
        lockOrderItems(order).forEach((item, inventory) -> moveStock(
                inventory,
                item.getQuantity(),
                StockTransactionType.CANCEL,
                "Paid order #" + order.getId() + " cancelled",
                order,
                CurrentUser.username()
        ));
    }

    private InventoryResponse updateInventory(Integer productId, Integer quantityChange, StockTransactionType transactionType, String reason) {
        Inventory inventory = lockInventory(productId);

        int newQuantity = inventory.getQuantity() + quantityChange;

        if (newQuantity < 0) {
            throw new InsufficientStockException(
                    "Insufficient stock for product id: "
                            + productId
            );
        }

        int held = stockHolds.held(productId);

        if (quantityChange < 0 && newQuantity < held) {
            throw new InsufficientStockException(
                    "Insufficient stock not held by unpaid orders for product id: "
                            + productId
            );
        }

        moveStock(inventory, quantityChange, transactionType, reason, null, CurrentUser.username());

        return mapToResponse(inventory, held);
    }

    private void moveStock(Inventory inventory, int quantityChange, StockTransactionType type, String reason, CustomerOrder order, String changedBy) {
        inventory.setQuantity(inventory.getQuantity() + quantityChange);
        inventoryRepository.save(inventory);

        StockTransaction transaction = new StockTransaction();

        transaction.setInventory(inventory);
        transaction.setType(type);
        transaction.setQuantity(quantityChange);
        transaction.setReason(reason);
        transaction.setOrder(order);
        transaction.setChangedBy(changedBy);
        transaction.setCreatedAt(clock.instant());

        stockTransactionRepository.save(transaction);
    }

    // Rows are locked in product id order, the same order checkout uses, so the two can't deadlock.
    private Map<OrderItem, Inventory> lockOrderItems(CustomerOrder order) {
        Map<OrderItem, Inventory> locked = new LinkedHashMap<>();

        orderItemRepository.findByOrderId(order.getId())
                .stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .forEach(item -> locked.put(item, lockInventory(item.getProduct().getId())));

        return locked;
    }

    private Inventory lockInventory(Integer productId) {
        return inventoryRepository.findByProductIdForUpdate(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Inventory not found for product id: "
                                        + productId
                        )
                );
    }

    private Inventory getInventory(Integer productId) {
        return inventoryRepository.findByProductId(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Inventory not found for product id: "
                                        + productId
                        )
                );
    }

    private Page<InventoryResponse> mapPage(Page<Inventory> page) {
        Map<Integer, Integer> held = stockHolds.heldByProduct(
                page.getContent().stream().map(inventory -> inventory.getProduct().getId()).toList()
        );

        return page.map(inventory -> mapToResponse(inventory, held.getOrDefault(inventory.getProduct().getId(), 0)));
    }

    private InventoryResponse mapToResponse(Inventory inventory, int held) {
        int availableQuantity = StockHolds.available(inventory, held);

        return new InventoryResponse(
                inventory.getId(),
                inventory.getProduct().getId(),
                inventory.getProduct().getName(),
                inventory.getProduct().getCategory().getId(),
                inventory.getProduct().getCategory().getName(),
                inventory.getQuantity(),
                held,
                availableQuantity,
                inventory.getMinimumStock(),
                availableQuantity <= inventory.getMinimumStock()
        );
    }
}
