package com.bakery.inventory.service;

import com.bakery.inventory.dto.inventory.*;
import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.Inventory;
import com.bakery.inventory.entity.OrderItem;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.StockBatch;
import com.bakery.inventory.entity.StockTransaction;
import com.bakery.inventory.entity.StockTransactionType;
import com.bakery.inventory.entity.Supplier;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.OrderItemRepository;
import com.bakery.inventory.repository.StockBatchRepository;
import com.bakery.inventory.repository.StockTransactionRepository;
import com.bakery.inventory.repository.SupplierRepository;
import com.bakery.inventory.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
    private final StockBatchRepository stockBatchRepository;
    private final SupplierRepository supplierRepository;
    private final StockHolds stockHolds;
    private final ExpiredStock expiredStock;
    private final Clock clock;


    @Override
    @Transactional(readOnly = true)
    public InventoryResponse getInventoryByProductId(Integer productId) {
        Inventory inventory = getInventory(productId);

        return mapToResponse(inventory);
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
                LocalDate.now(clock),
                pageable
        ));
    }

    @Override
    public InventorySummaryResponse summarizeInventory(Integer categoryId, String text) {
        long items = 0, out = 0, low = 0, totalUnits = 0, availableUnits = 0;

        for (InventoryRepository.StockFigures row : inventoryRepository.stockFigures(
                categoryId, SearchText.text(text), SearchText.id(text), clock.instant(), LocalDate.now(clock))) {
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
        if (request.getExpiresOn() != null && request.getExpiresOn().isBefore(LocalDate.now(clock))) {
            throw new BusinessRuleException("This delivery has already expired: " + request.getExpiresOn());
        }

        Inventory inventory = lockInventory(productId);

        StockBatch batch = newBatch(inventory);
        batch.setSupplier(request.getSupplierId() == null ? null : getActiveSupplier(request.getSupplierId()));
        batch.setUnitCost(request.getUnitCost());
        batch.setExpiresOn(request.getExpiresOn());
        stockBatchRepository.save(batch);

        moveStock(batch, request.getQuantity(), StockTransactionType.PURCHASE, request.getReason(), null, CurrentUser.username());

        return mapToResponse(inventory);
    }

    @Override
    @Transactional
    public InventoryResponse returnStock(Integer productId, SupplierReturnRequest request) {
        return takeFromStock(
                productId,
                request.getBatchId(),
                request.getQuantity(),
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

        if (adjustment < 0) {
            return takeFromStock(productId, null, -adjustment, StockTransactionType.ADJUSTMENT, request.getReason());
        }

        if (adjustment > 0) {
            // Which delivery the extra units came from is unknown. The batch that sells next is the safe guess:
            // they can't end up with a later expiry date than their real one.
            StockBatch batch = sellable(stockBatchRepository.findInStock(inventory.getId())).stream()
                    .findFirst()
                    .orElseGet(() -> openingBatch(inventory));

            moveStock(batch, adjustment, StockTransactionType.ADJUSTMENT, request.getReason(), null, CurrentUser.username());
        }

        return mapToResponse(inventory);
    }

    @Override
    @Transactional
    public InventoryResponse updateMinimumStock(Integer productId, MinimumStockUpdateRequest request) {
        Inventory inventory = getInventory(productId);

        inventory.setMinimumStock(request.getMinimumStock());

        Inventory updatedInventory = inventoryRepository.save(inventory);

        return mapToResponse(updatedInventory);
    }

    @Override
    public Page<InventoryResponse> getLowStockProducts(Pageable pageable) {
        return mapPage(inventoryRepository.findLowStock(clock.instant(), LocalDate.now(clock), pageable));
    }

    @Override
    public Page<InventoryResponse> getOutOfStockProducts(Pageable pageable) {
        return mapPage(inventoryRepository.findOutOfStock(clock.instant(), LocalDate.now(clock), pageable));
    }

    @Override
    @Transactional
    public InventoryResponse recordDamage(Integer productId, StockDamageRequest request) {
        return takeFromStock(
                productId,
                request.getBatchId(),
                request.getQuantity(),
                StockTransactionType.DAMAGE,
                request.getReason()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockBatchResponse> getBatches(Integer productId, Integer expiringWithinDays, String text, Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        LocalDate expiresBy = expiringWithinDays == null ? null : today.plusDays(expiringWithinDays);

        return stockBatchRepository.search(productId, expiresBy, SearchText.text(text), SearchText.id(text), pageable)
                .map(batch -> mapToResponse(batch, today));
    }

    @Override
    @Transactional
    public InventoryResponse writeOffBatch(Integer batchId) {
        Integer productId = stockBatchRepository.findProductId(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found with id: " + batchId));

        // Read after locking, so the quantity can't change before it is taken.
        Inventory inventory = lockInventory(productId);
        StockBatch batch = pickBatch(stockBatchRepository.findInStock(inventory.getId()), batchId);

        String reason = batch.isSellableOn(LocalDate.now(clock))
                ? "Batch #" + batchId + " written off"
                : "Batch #" + batchId + " written off, expired " + batch.getExpiresOn();

        return takeFromStock(productId, batchId, batch.getQuantity(), StockTransactionType.DAMAGE, reason);
    }

    @Override
    @Transactional
    public boolean sellOrderStock(CustomerOrder order) {
        Map<OrderItem, Inventory> lockedItems = lockOrderItems(order);

        boolean holdExpired = order.getExpiresAt() == null || !order.getExpiresAt().isAfter(clock.instant());

        // A live hold is already counted against every other checkout, so only units that expired since can be
        // missing; after the hold runs out, the units must also be free of everyone else's holds.
        Map<Integer, Integer> held = holdExpired
                ? stockHolds.heldByProduct(lockedItems.keySet().stream().map(item -> item.getProduct().getId()).toList())
                : Map.of();

        Map<OrderItem, List<StockBatch>> batches = new LinkedHashMap<>();

        for (Map.Entry<OrderItem, Inventory> entry : lockedItems.entrySet()) {
            OrderItem item = entry.getKey();
            List<StockBatch> sellable = sellable(stockBatchRepository.findInStock(entry.getValue().getId()));

            if (item.getQuantity() > units(sellable) - held.getOrDefault(item.getProduct().getId(), 0)) {
                return false;
            }

            batches.put(item, sellable);
        }

        // The buyer, not the signed-in user: Razorpay's webhook can confirm a payment with nobody signed in.
        String buyer = order.getUser().getUsername();

        batches.forEach((item, sellable) -> split(sellable, item.getQuantity()).forEach((batch, units) -> moveStock(
                batch,
                -units,
                StockTransactionType.SALE,
                "Customer order payment confirmed",
                order,
                buyer
        )));

        return true;
    }

    @Override
    @Transactional
    public void restockCancelledOrder(CustomerOrder order) {
        Map<OrderItem, Inventory> lockedItems = lockOrderItems(order);
        List<StockTransaction> sales = stockTransactionRepository.findByOrderIdAndType(order.getId(), StockTransactionType.SALE);

        lockedItems.forEach((item, inventory) -> {
            int left = item.getQuantity();

            for (StockTransaction sale : sales) {
                if (sale.getBatch() != null && sale.getInventory().getId().equals(inventory.getId())) {
                    restock(sale.getBatch(), -sale.getQuantity(), order);
                    left += sale.getQuantity();
                }
            }

            // Sold before stock was kept in batches.
            if (left > 0) {
                restock(openingBatch(inventory), left, order);
            }
        });
    }

    private void restock(StockBatch batch, int units, CustomerOrder order) {
        moveStock(
                batch,
                units,
                StockTransactionType.CANCEL,
                "Paid order #" + order.getId() + " cancelled",
                order,
                CurrentUser.username()
        );
    }

    /** Takes units from one batch, or from the earliest expiry onwards when batchId is null. Expired units can go too. */
    private InventoryResponse takeFromStock(Integer productId, Integer batchId, int quantity, StockTransactionType type, String reason) {
        Inventory inventory = lockInventory(productId);

        List<StockBatch> inStock = stockBatchRepository.findInStock(inventory.getId());
        List<StockBatch> source = batchId == null ? inStock : List.of(pickBatch(inStock, batchId));

        if (quantity > units(source)) {
            throw new InsufficientStockException(
                    "Insufficient stock for product id: "
                            + productId
            );
        }

        int sellableBefore = units(sellable(inStock));
        Map<StockBatch, Integer> taken = split(source, quantity);
        int sellableTaken = taken.entrySet().stream()
                .filter(entry -> entry.getKey().isSellableOn(LocalDate.now(clock)))
                .mapToInt(Map.Entry::getValue)
                .sum();

        if (sellableTaken > 0 && sellableBefore - sellableTaken < stockHolds.held(productId)) {
            throw new InsufficientStockException(
                    "Insufficient stock not held by unpaid orders for product id: "
                            + productId
            );
        }

        taken.forEach((batch, units) -> moveStock(batch, -units, type, reason, null, CurrentUser.username()));

        return mapToResponse(inventory);
    }

    /** How many units to take from each batch, using them up in the order given. The batches must have enough. */
    private static Map<StockBatch, Integer> split(List<StockBatch> batches, int quantity) {
        Map<StockBatch, Integer> taken = new LinkedHashMap<>();
        int left = quantity;

        for (StockBatch batch : batches) {
            if (left == 0) {
                break;
            }

            int units = Math.min(left, batch.getQuantity());
            taken.put(batch, units);
            left -= units;
        }

        return taken;
    }

    private static int units(List<StockBatch> batches) {
        return batches.stream().mapToInt(StockBatch::getQuantity).sum();
    }

    private List<StockBatch> sellable(List<StockBatch> batches) {
        LocalDate today = LocalDate.now(clock);

        return batches.stream().filter(batch -> batch.isSellableOn(today)).toList();
    }

    private static StockBatch pickBatch(List<StockBatch> inStock, Integer batchId) {
        return inStock.stream()
                .filter(batch -> batch.getId().equals(batchId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("This product has no units left in batch #" + batchId));
    }

    private StockBatch newBatch(Inventory inventory) {
        StockBatch batch = new StockBatch();
        batch.setInventory(inventory);
        batch.setQuantity(0);
        batch.setReceivedAt(clock.instant());

        return batch;
    }

    /** The product's batch for units of unknown origin, created if it has none. */
    private StockBatch openingBatch(Inventory inventory) {
        return stockBatchRepository
                .findFirstByInventoryIdAndExpiresOnIsNullAndSupplierIsNullAndUnitCostIsNullOrderById(inventory.getId())
                .orElseGet(() -> stockBatchRepository.save(newBatch(inventory)));
    }

    private Supplier getActiveSupplier(Integer supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + supplierId));

        if (!Boolean.TRUE.equals(supplier.getIsActive())) {
            throw new BusinessRuleException("Supplier is inactive: " + supplier.getName());
        }

        return supplier;
    }

    /** The only place stock changes: the batch, the product's total and the history always move together. */
    private void moveStock(StockBatch batch, int quantityChange, StockTransactionType type, String reason, CustomerOrder order, String changedBy) {
        Inventory inventory = batch.getInventory();

        batch.setQuantity(batch.getQuantity() + quantityChange);
        stockBatchRepository.save(batch);

        inventory.setQuantity(inventory.getQuantity() + quantityChange);
        inventoryRepository.save(inventory);

        StockTransaction transaction = new StockTransaction();

        transaction.setInventory(inventory);
        transaction.setBatch(batch);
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
        List<Integer> productIds = page.getContent().stream().map(inventory -> inventory.getProduct().getId()).toList();
        Map<Integer, Integer> expired = expiredStock.expiredByProduct(productIds);
        Map<Integer, Integer> held = stockHolds.heldByProduct(productIds);

        return page.map(inventory -> {
            Integer productId = inventory.getProduct().getId();

            return mapToResponse(inventory, expired.getOrDefault(productId, 0), held.getOrDefault(productId, 0));
        });
    }

    private InventoryResponse mapToResponse(Inventory inventory) {
        Integer productId = inventory.getProduct().getId();

        return mapToResponse(inventory, expiredStock.expired(productId), stockHolds.held(productId));
    }

    private InventoryResponse mapToResponse(Inventory inventory, int expired, int held) {
        int availableQuantity = StockHolds.available(inventory, expired, held);

        return new InventoryResponse(
                inventory.getId(),
                inventory.getProduct().getId(),
                inventory.getProduct().getName(),
                inventory.getProduct().getCategory().getId(),
                inventory.getProduct().getCategory().getName(),
                inventory.getQuantity(),
                held,
                expired,
                availableQuantity,
                inventory.getMinimumStock(),
                availableQuantity <= inventory.getMinimumStock()
        );
    }

    private static StockBatchResponse mapToResponse(StockBatch batch, LocalDate today) {
        Product product = batch.getInventory().getProduct();
        Supplier supplier = batch.getSupplier();

        return new StockBatchResponse(
                batch.getId(),
                product.getId(),
                product.getName(),
                supplier == null ? null : supplier.getId(),
                supplier == null ? null : supplier.getName(),
                batch.getQuantity(),
                batch.getUnitCost(),
                batch.getExpiresOn(),
                batch.getExpiresOn() == null ? null : ChronoUnit.DAYS.between(today, batch.getExpiresOn()),
                batch.getReceivedAt()
        );
    }
}
