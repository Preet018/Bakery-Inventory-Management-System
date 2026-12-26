package com.bakery.inventory.service;

import java.time.Clock;
import com.bakery.inventory.dto.inventory.InventoryResponse;
import com.bakery.inventory.dto.inventory.StockAdjustmentRequest;
import com.bakery.inventory.dto.inventory.StockDamageRequest;
import com.bakery.inventory.dto.inventory.StockPurchaseRequest;
import com.bakery.inventory.entity.Category;
import com.bakery.inventory.entity.Inventory;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.StockBatch;
import com.bakery.inventory.entity.StockTransaction;
import com.bakery.inventory.entity.StockTransactionType;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.StockBatchRepository;
import com.bakery.inventory.repository.StockTransactionRepository;
import com.bakery.inventory.repository.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bakery.inventory.entity.CustomerOrder;
import com.bakery.inventory.entity.OrderItem;
import com.bakery.inventory.repository.OrderItemRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceImplTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository stockTransactionRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private StockBatchRepository stockBatchRepository;

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private StockHolds stockHolds;

    @Mock
    private ExpiredStock expiredStock;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private InventoryServiceImpl inventoryService;

    private Inventory createInventory(
            int productId,
            int quantity
    ) {
        Product product = new Product();
        product.setId(productId);
        product.setName("Croissant");
        Category category = new Category();
        category.setId(1);
        category.setName("Pastries");
        product.setCategory(category);

        Inventory inventory = new Inventory();
        inventory.setId(1);
        inventory.setProduct(product);
        inventory.setQuantity(quantity);
        inventory.setMinimumStock(10);

        return inventory;
    }

    @Test
    void purchaseStock_shouldIncreaseQuantity() {
        Inventory inventory =
                createInventory(1, 50);

        StockPurchaseRequest request =
                new StockPurchaseRequest(
                        20,
                        "Weekly purchase",
                        null,
                        null,
                        null
                );

        when(inventoryRepository.findByProductIdForUpdate(1))
                .thenReturn(java.util.Optional.of(inventory));

        when(inventoryRepository.save(inventory))
                .thenReturn(inventory);

        when(stockHolds.held(1))
                .thenReturn(10);

        InventoryResponse response =
                inventoryService.purchaseStock(1, request);

        assertEquals(70, inventory.getQuantity());
        assertEquals(60, response.getAvailableQuantity());

        ArgumentCaptor<StockTransaction> captor =
                ArgumentCaptor.forClass(StockTransaction.class);

        verify(stockTransactionRepository)
                .save(captor.capture());

        assertEquals(
                StockTransactionType.PURCHASE,
                captor.getValue().getType()
        );

        assertEquals(
                20,
                captor.getValue().getQuantity()
        );
    }

    @Test
    void recordDamage_shouldThrowException_whenStockBecomesNegative() {
        Inventory inventory =
                createInventory(1, 5);

        StockDamageRequest request =
                new StockDamageRequest(
                        10,
                        "Damaged stock",
                        null
                );

        when(inventoryRepository.findByProductIdForUpdate(1))
                .thenReturn(java.util.Optional.of(inventory));

        InsufficientStockException exception =
                assertThrows(
                        InsufficientStockException.class,
                        () -> inventoryService.recordDamage(1, request)
                );

        assertEquals(
                "Insufficient stock for product id: 1",
                exception.getMessage()
        );

        verify(inventoryRepository, never())
                .save(any(Inventory.class));

        verifyNoInteractions(stockTransactionRepository);
    }

    @Test
    void adjustStock_shouldRejectQuantityBelowStockHeldByUnpaidOrders() {
        Inventory inventory =
                createInventory(1, 50);

        StockAdjustmentRequest request =
                new StockAdjustmentRequest(
                        20,
                        "Stock count correction"
                );

        when(inventoryRepository.findByProductIdForUpdate(1))
                .thenReturn(java.util.Optional.of(inventory));

        when(stockHolds.held(1))
                .thenReturn(30);

        BusinessRuleException exception =
                assertThrows(
                        BusinessRuleException.class,
                        () -> inventoryService.adjustStock(1, request)
                );

        assertEquals(
                "Adjusted stock cannot be less than stock held by unpaid orders for product id: 1",
                exception.getMessage()
        );

        verify(inventoryRepository, never())
                .save(any(Inventory.class));

        verifyNoInteractions(stockTransactionRepository);
    }

    /** One batch with all of the product's stock. */
    private StockBatch inOneBatch(Inventory inventory) {
        StockBatch batch = new StockBatch();
        batch.setId(1);
        batch.setInventory(inventory);
        batch.setQuantity(inventory.getQuantity());

        return batch;
    }

    private CustomerOrder orderWithItem(Inventory inventory, int quantity, Instant expiresAt) {
        CustomerOrder order = new CustomerOrder();
        order.setId(500);
        order.setExpiresAt(expiresAt);
        order.setUser(new UserAccount());

        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProduct(inventory.getProduct());
        item.setQuantity(quantity);

        when(orderItemRepository.findByOrderId(500)).thenReturn(List.of(item));
        when(inventoryRepository.findByProductIdForUpdate(inventory.getProduct().getId()))
                .thenReturn(java.util.Optional.of(inventory));

        return order;
    }

    @Test
    void sellOrderStock_shouldDeductStockForOrderWithLiveHold() {
        Inventory inventory = createInventory(1, 5);
        CustomerOrder order = orderWithItem(inventory, 2, Instant.now().plusSeconds(600));
        StockBatch batch = inOneBatch(inventory);
        when(stockBatchRepository.findInStock(1)).thenReturn(List.of(batch));

        assertTrue(inventoryService.sellOrderStock(order));

        assertEquals(3, inventory.getQuantity());
        assertEquals(3, batch.getQuantity());

        ArgumentCaptor<StockTransaction> captor = ArgumentCaptor.forClass(StockTransaction.class);
        verify(stockTransactionRepository).save(captor.capture());
        assertEquals(StockTransactionType.SALE, captor.getValue().getType());
        assertEquals(-2, captor.getValue().getQuantity());
        assertSame(order, captor.getValue().getOrder());
        verifyNoInteractions(stockHolds);
    }

    @Test
    void sellOrderStock_shouldRefuseExpiredOrderWhenOthersNowHoldTheStock() {
        Inventory inventory = createInventory(1, 5);
        CustomerOrder order = orderWithItem(inventory, 2, Instant.now().minusSeconds(60));

        when(stockHolds.heldByProduct(List.of(1))).thenReturn(Map.of(1, 4));
        when(stockBatchRepository.findInStock(1)).thenReturn(List.of(inOneBatch(inventory)));

        assertFalse(inventoryService.sellOrderStock(order));

        assertEquals(5, inventory.getQuantity());
        verifyNoInteractions(stockTransactionRepository);
    }

    @Test
    void restockCancelledOrder_shouldPutStockBackWithCancelTransaction() {
        Inventory inventory = createInventory(1, 5);
        CustomerOrder order = orderWithItem(inventory, 2, null);

        StockBatch batch = inOneBatch(inventory);
        StockTransaction sale = new StockTransaction();
        sale.setInventory(inventory);
        sale.setBatch(batch);
        sale.setQuantity(-2);
        when(stockTransactionRepository.findByOrderIdAndType(500, StockTransactionType.SALE)).thenReturn(List.of(sale));

        inventoryService.restockCancelledOrder(order);

        assertEquals(7, inventory.getQuantity());
        assertEquals(7, batch.getQuantity());

        ArgumentCaptor<StockTransaction> captor = ArgumentCaptor.forClass(StockTransaction.class);
        verify(stockTransactionRepository).save(captor.capture());
        assertEquals(StockTransactionType.CANCEL, captor.getValue().getType());
        assertEquals(2, captor.getValue().getQuantity());
    }
}
