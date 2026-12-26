package com.bakery.inventory.service;

import java.time.Clock;
import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.OrderItemRepository;
import com.bakery.inventory.repository.ProductRepository;
import com.bakery.inventory.repository.SavedAddressRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerOrderServiceImplTest {

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private SavedAddressRepository savedAddressRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockHolds stockHolds;

    @Mock
    private ExpiredStock expiredStock;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PaymentService paymentService;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private CustomerOrderServiceImpl customerOrderService;

    private UserAccount createCustomer(int id) {
        Role role = new Role();
        role.setName("CUSTOMER");

        UserAccount user = new UserAccount();
        user.setId(id);
        user.setUsername("customer" + id);
        user.setRole(role);
        user.setActive(true);
        user.setEmailVerified(true);

        return user;
    }

    private SavedAddress createAddress(
            int id,
            UserAccount user
    ) {
        SavedAddress address =
                new SavedAddress();

        address.setId(id);
        address.setUser(user);
        address.setLabel("Home");
        address.setAddressLine("123 Main Street");
        address.setCity("Bangalore");
        address.setState("Karnataka");
        address.setPostalCode("560001");
        address.setIsDefault(true);

        return address;
    }

    private Product createProduct(
            int id,
            boolean active
    ) {
        Product product =
                new Product();

        product.setId(id);
        product.setName("Chocolate Cake");
        product.setPrice(
                new BigDecimal("500.00")
        );
        product.setIsActive(active);

        return product;
    }

    private CustomerOrder createOrder(
            int id,
            UserAccount user,
            OrderStatus status
    ) {
        CustomerOrder order =
                new CustomerOrder();

        order.setId(id);
        order.setUser(user);
        order.setTotalAmount(
                new BigDecimal("500.00")
        );
        order.setOrderStatus(status);

        return order;
    }

    private Inventory createInventory(int quantity) {
        Inventory inventory = new Inventory();
        inventory.setQuantity(quantity);
        inventory.setMinimumStock(0);
        return inventory;
    }

    private void stubCheckoutBasics(UserAccount customer, SavedAddress address) {
        when(userAccountRepository.findById(customer.getId()))
                .thenReturn(Optional.of(customer));

        when(savedAddressRepository.findByIdAndUserId(address.getId(), customer.getId()))
                .thenReturn(Optional.of(address));

        when(customerOrderRepository.save(any(CustomerOrder.class)))
                .thenAnswer(invocation -> {
                    CustomerOrder order = invocation.getArgument(0);
                    order.setId(500);
                    return order;
                });
    }

    @Test
    void createOrder_shouldRejectWhenUnpaidOrdersHoldTheStock() {
        UserAccount customer = createCustomer(1);
        SavedAddress address = createAddress(10, customer);

        stubCheckoutBasics(customer, address);

        when(productRepository.findById(100)).thenReturn(Optional.of(createProduct(100, true)));
        when(inventoryRepository.findByProductIdForUpdate(100)).thenReturn(Optional.of(createInventory(5)));
        when(stockHolds.held(100)).thenReturn(5);

        CustomerOrderCreateRequest request = new CustomerOrderCreateRequest(
                "9876543210", 10, PaymentMethod.NETBANKING, List.of(new OrderItemRequest(100, 1)));

        assertThrows(InsufficientStockException.class, () -> customerOrderService.createOrder(1, request));

        verifyNoInteractions(paymentService);
        verify(orderItemRepository, never()).saveAll(anyList());
    }

    @Test
    void createOrder_shouldMergeRepeatedProductIntoOneLine() {
        UserAccount customer = createCustomer(1);
        SavedAddress address = createAddress(10, customer);

        stubCheckoutBasics(customer, address);

        when(productRepository.findById(100)).thenReturn(Optional.of(createProduct(100, true)));
        when(inventoryRepository.findByProductIdForUpdate(100)).thenReturn(Optional.of(createInventory(5)));
        when(stockHolds.held(100)).thenReturn(0);

        CustomerOrderCreateRequest request = new CustomerOrderCreateRequest(
                "9876543210", 10, PaymentMethod.NETBANKING,
                List.of(new OrderItemRequest(100, 1), new OrderItemRequest(100, 2)));

        customerOrderService.createOrder(1, request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OrderItem>> items = ArgumentCaptor.forClass(List.class);
        verify(orderItemRepository).saveAll(items.capture());

        assertEquals(1, items.getValue().size());
        assertEquals(3, items.getValue().get(0).getQuantity());
        verify(inventoryRepository, times(1)).findByProductIdForUpdate(100);
    }

    @Test
    void updateOrderStatus_shouldNotConfirmUnpaidOrder() {
        CustomerOrder order = createOrder(500, createCustomer(1), OrderStatus.PENDING_PAYMENT);

        when(customerOrderRepository.findByIdForUpdate(500)).thenReturn(Optional.of(order));

        assertThrows(BusinessRuleException.class,
                () -> customerOrderService.updateOrderStatus(500, OrderStatus.CONFIRMED));

        assertEquals(OrderStatus.PENDING_PAYMENT, order.getOrderStatus());
    }

    @Test
    void cancelOrder_shouldRestockPaidOrderAndRequestRefundAfterCommit() {
        UserAccount customer = createCustomer(1);
        CustomerOrder order = createOrder(500, customer, OrderStatus.CONFIRMED);

        Payment payment = new Payment();
        payment.setId(9);
        payment.setOrder(order);
        payment.setPaymentStatus(PaymentStatus.PAID);
        order.setPayment(payment);

        when(customerOrderRepository.findByIdForUpdate(500)).thenReturn(Optional.of(order));
        when(customerOrderRepository.save(order)).thenReturn(order);

        customerOrderService.cancelOrder(500, 1, RoleName.CUSTOMER);

        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        assertEquals(PaymentStatus.REQUIRES_REFUND, payment.getPaymentStatus());
        verify(inventoryService).restockCancelledOrder(order);
        verify(eventPublisher).publishEvent(new RefundRequestedEvent(500, OrderEmail.Type.CANCELLED));
        verifyNoInteractions(paymentService);
    }

    @Test
    void cancelOrder_shouldJustEndHoldOfUnpaidOrder() {
        CustomerOrder order = createOrder(500, createCustomer(1), OrderStatus.PENDING_PAYMENT);

        when(customerOrderRepository.findByIdForUpdate(500)).thenReturn(Optional.of(order));
        when(customerOrderRepository.save(order)).thenReturn(order);

        customerOrderService.cancelOrder(500, 1, RoleName.CUSTOMER);

        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        verifyNoInteractions(inventoryService, eventPublisher);
    }

    @Test
    void createOrder_shouldCreateOrderForCustomer() {
        UserAccount customer =
                createCustomer(1);

        SavedAddress address =
                createAddress(10, customer);

        Product product =
                createProduct(100, true);

        CustomerOrderCreateRequest request =
                new CustomerOrderCreateRequest(
                        "9876543210",
                        10,
                        PaymentMethod.NETBANKING,
                        List.of(
                                new OrderItemRequest(
                                        100,
                                        1
                                )
                        )
                );

        when(userAccountRepository.findById(1))
                .thenReturn(Optional.of(customer));

        when(savedAddressRepository
                .findByIdAndUserId(10, 1))
                .thenReturn(Optional.of(address));

        when(customerOrderRepository.save(any(CustomerOrder.class)))
                .thenAnswer(invocation -> {
                    CustomerOrder order =
                            invocation.getArgument(0);

                    if (order.getId() == null) {
                        order.setId(500);
                    }

                    return order;
                });

        when(productRepository.findById(100))
                .thenReturn(Optional.of(product));

        when(inventoryRepository.findByProductIdForUpdate(100))
                .thenReturn(Optional.of(createInventory(5)));

        when(stockHolds.held(100))
                .thenReturn(4);

        when(orderItemRepository.saveAll(anyList()))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        when(paymentService.createPayment(
                eq(500),
                eq(PaymentMethod.NETBANKING),
                eq(new BigDecimal("500.00"))
        )).thenReturn(null);

        when(orderItemRepository.findWithProductByOrderIdIn(List.of(500)))
                .thenReturn(List.of());

        CustomerOrderResponse response =
                customerOrderService.createOrder(
                        1,
                        request
                );

        assertNotNull(response);
        assertEquals(500, response.getId());
        assertEquals(
                new BigDecimal("500.00"),
                response.getTotalAmount()
        );

        assertNotNull(response.getExpiresAt());

        verify(paymentService)
                .createPayment(
                        500,
                        PaymentMethod.NETBANKING,
                        new BigDecimal("500.00")
                );
    }

    @Test
    void createOrder_shouldRejectInactiveProduct() {
        UserAccount customer =
                createCustomer(1);

        SavedAddress address =
                createAddress(10, customer);

        Product product =
                createProduct(100, false);

        CustomerOrderCreateRequest request =
                new CustomerOrderCreateRequest(
                        "9876543210",
                        10,
                        PaymentMethod.NETBANKING,
                        List.of(
                                new OrderItemRequest(
                                        100,
                                        1
                                )
                        )
                );

        when(userAccountRepository.findById(1))
                .thenReturn(Optional.of(customer));

        when(savedAddressRepository
                .findByIdAndUserId(10, 1))
                .thenReturn(Optional.of(address));

        when(customerOrderRepository.save(any(CustomerOrder.class)))
                .thenAnswer(invocation -> {
                    CustomerOrder order =
                            invocation.getArgument(0);

                    order.setId(500);

                    return order;
                });

        when(productRepository.findById(100))
                .thenReturn(Optional.of(product));

        BusinessRuleException exception =
                assertThrows(
                        BusinessRuleException.class,
                        () -> customerOrderService.createOrder(
                                1,
                                request
                        )
                );

        assertEquals(
                "Product is inactive with id: 100",
                exception.getMessage()
        );

        verifyNoInteractions(
                inventoryRepository,
                paymentService
        );
    }

    @Test
    void getOrderById_shouldRejectAnotherUsersOrder() {

        UserAccount owner =
                createCustomer(1);

        CustomerOrder order =
                createOrder(
                        500,
                        owner,
                        OrderStatus.PLACED
                );

        when(customerOrderRepository.findById(500))
                .thenReturn(Optional.of(order));

        AccessDeniedException exception = // CHANGE
                assertThrows(
                        AccessDeniedException.class, // CHANGE
                        () -> customerOrderService.getOrderById(
                                500,
                                2,
                                RoleName.CUSTOMER
                        )
                );

        assertEquals(
                "You are not authorized to access this order.",
                exception.getMessage()
        );

        verify(orderItemRepository, never())
                .findWithProductByOrderIdIn(any());
    }

    @Test
    void updateOrderStatus_shouldRejectInvalidTransition() {
        UserAccount customer =
                createCustomer(1);

        CustomerOrder order =
                createOrder(
                        500,
                        customer,
                        OrderStatus.PLACED
                );

        when(customerOrderRepository.findByIdForUpdate(500))
                .thenReturn(Optional.of(order));

        BusinessRuleException exception =
                assertThrows(
                        BusinessRuleException.class,
                        () -> customerOrderService.updateOrderStatus(
                                500,
                                OrderStatus.DELIVERED
                        )
                );

        assertEquals(
                "Invalid order status transition: PLACED -> DELIVERED",
                exception.getMessage()
        );

        verify(customerOrderRepository, never())
                .save(any(CustomerOrder.class));
    }
}