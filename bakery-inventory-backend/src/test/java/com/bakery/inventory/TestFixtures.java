package com.bakery.inventory;

import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.dto.payment.PaymentGatewayOrder;
import com.bakery.inventory.dto.payment.PaymentGatewayRefund;
import com.bakery.inventory.dto.payment.PaymentGatewayVerification;
import com.bakery.inventory.dto.payment.PaymentVerificationRequest;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.repository.*;
import com.bakery.inventory.service.CustomerOrderService;
import com.bakery.inventory.service.PaymentGateway;
import com.bakery.inventory.service.PaymentService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/** Builds real rows in the test database for integration tests. Names are random so runs never collide. */
@Component
public class TestFixtures {

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final SavedAddressRepository savedAddressRepository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final StockBatchRepository stockBatchRepository;
    private final CustomerOrderService customerOrderService;
    private final PaymentService paymentService;

    public TestFixtures(UserAccountRepository userAccountRepository, RoleRepository roleRepository,
                        SavedAddressRepository savedAddressRepository, CategoryRepository categoryRepository,
                        SupplierRepository supplierRepository, ProductRepository productRepository,
                        InventoryRepository inventoryRepository, StockBatchRepository stockBatchRepository, CustomerOrderService customerOrderService,
                        PaymentService paymentService) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.savedAddressRepository = savedAddressRepository;
        this.categoryRepository = categoryRepository;
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.stockBatchRepository = stockBatchRepository;
        this.customerOrderService = customerOrderService;
        this.paymentService = paymentService;
    }

    public record Customer(UserAccount user, SavedAddress address) {
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public Customer customer() {
        String unique = unique();

        UserAccount user = new UserAccount();
        user.setUsername("it_" + unique);
        user.setEmail("it_" + unique + "@example.com");
        user.setPasswordHash("not-used");
        user.setEmailVerified(true);
        user.setActive(true);
        user.setRole(roleRepository.findByName("CUSTOMER").orElseThrow());
        user = userAccountRepository.save(user);

        SavedAddress address = new SavedAddress();
        address.setUser(user);
        address.setLabel("Home");
        address.setAddressLine("1 Test Street");
        address.setCity("Bengaluru");
        address.setState("Karnataka");
        address.setPostalCode("560001");
        address.setLatitude(new BigDecimal("12.97189100"));
        address.setLongitude(new BigDecimal("77.64115100"));
        address.setIsDefault(true);

        return new Customer(user, savedAddressRepository.save(address));
    }

    public Product productWithStock(int quantity) {
        String unique = unique();

        Category category = new Category();
        category.setName("it-cat-" + unique);

        Supplier supplier = new Supplier();
        supplier.setName("it-supplier-" + unique);
        supplier.setIsActive(true);

        Product product = new Product();
        product.setName("it-product-" + unique);
        product.setPrice(new BigDecimal("100.00"));
        product.setCategory(categoryRepository.save(category));
        product.setSupplier(supplierRepository.save(supplier));
        product.setIsActive(true);
        product = productRepository.save(product);

        Inventory inventory = new Inventory();
        inventory.setProduct(product);
        inventory.setQuantity(quantity);
        inventory.setMinimumStock(0);
        inventory = inventoryRepository.save(inventory);

        if (quantity > 0) {
            saveBatch(inventory, quantity, null);
        }

        return product;
    }

    /** Adds a batch of a product straight to the database, so it can already be past its expiry date. */
    public StockBatch addBatch(Product product, int quantity, LocalDate expiresOn) {
        Inventory inventory = inventoryRepository.findByProductId(product.getId()).orElseThrow();
        inventory.setQuantity(inventory.getQuantity() + quantity);

        return saveBatch(inventoryRepository.save(inventory), quantity, expiresOn);
    }

    private StockBatch saveBatch(Inventory inventory, int quantity, LocalDate expiresOn) {
        StockBatch batch = new StockBatch();
        batch.setInventory(inventory);
        batch.setQuantity(quantity);
        batch.setExpiresOn(expiresOn);
        batch.setReceivedAt(Instant.now());

        return stockBatchRepository.save(batch);
    }

    public CustomerOrderResponse order(Customer customer, Product product, int quantity) {
        return order(customer, List.of(new OrderItemRequest(product.getId(), quantity)));
    }

    public CustomerOrderResponse order(Customer customer, List<OrderItemRequest> items) {
        return customerOrderService.createOrder(customer.user().getId(), new CustomerOrderCreateRequest(
                "9876543210",
                customer.address().getId(),
                PaymentMethod.CREDIT_CARD,
                items
        ));
    }

    /** Makes a mocked Razorpay create orders, accept any signature and succeed at refunds. */
    public static void acceptAllPayments(PaymentGateway paymentGateway) {
        when(paymentGateway.createOrder(anyInt(), any(), any()))
                .thenAnswer(call -> new PaymentGatewayOrder("order_rzp_" + call.getArgument(0), "rzp_test_key"));
        when(paymentGateway.verifyPayment(any(), any(), any(), any(), any()))
                .thenAnswer(call -> new PaymentGatewayVerification(call.getArgument(1), true));
        when(paymentGateway.initiateRefund(any(), any(), any(), any(), any()))
                .thenReturn(new PaymentGatewayRefund("rfnd_test", "processed", true));
    }

    /** Needs the PaymentGateway mocked with {@link #acceptAllPayments}. */
    public void pay(Customer customer, CustomerOrderResponse order) {
        paymentService.verifyAndConfirmPayment(
                order.getPayment().getId(),
                new PaymentVerificationRequest("pay_" + order.getId(), order.getPayment().getProviderOrderId(), "sig"),
                customer.user().getId(),
                RoleName.CUSTOMER
        );
    }
}
