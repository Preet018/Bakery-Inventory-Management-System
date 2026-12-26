package com.bakery.inventory.service;

import com.bakery.inventory.TestFixtures;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.dto.stocktransaction.StockTransactionResponse;
import com.bakery.inventory.dto.useraccount.AdminDeletionConfirmRequest;
import com.bakery.inventory.entity.Product;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.entity.StockTransactionType;
import com.bakery.inventory.entity.UserAccount;
import com.bakery.inventory.repository.RoleRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import com.bakery.inventory.security.AdminDeletionSecurityManager;
import com.bakery.inventory.security.CustomUserDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Stock history names whoever made each change, over real requests and the database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockChangeAuthorIntegrationTest {

    @MockitoBean
    private PaymentGateway paymentGateway;

    @Autowired private MockMvc mockMvc;
    @Autowired private TestFixtures fixtures;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserAccountService userAccountService;
    @Autowired private AdminDeletionSecurityManager adminDeletionSecurityManager;
    @Autowired private PaymentService paymentService;
    @Autowired private StockTransactionService stockTransactionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private UserAccount manager;
    private Product product;

    @BeforeEach
    void setUp() {
        TestFixtures.acceptAllPayments(paymentGateway);
        product = fixtures.productWithStock(10);

        String unique = UUID.randomUUID().toString().substring(0, 8);
        manager = new UserAccount();
        manager.setUsername("manager_" + unique);
        manager.setEmail("manager_" + unique + "@example.com");
        manager.setPasswordHash("not-used");
        manager.setEmailVerified(true);
        manager.setActive(true);
        manager.setRole(roleRepository.findByName(RoleName.INVENTORY_MANAGER.name()).orElseThrow());
        manager = userAccountRepository.save(manager);
    }

    private void changeStock(String operation, String body) throws Exception {
        mockMvc.perform(post("/api/inventory/" + product.getId() + "/" + operation)
                        .with(user(new CustomUserDetails(manager)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    /** The product's changes, oldest first. */
    private List<StockTransactionResponse> history() {
        return stockTransactionService.searchTransactions(
                new StockTransactionFilter(product.getId(), null, null, null, null, null, null),
                PageRequest.of(0, 20, Sort.by("id"))).getContent();
    }

    private List<String> authors() {
        return history().stream().map(StockTransactionResponse::getChangedBy).toList();
    }

    @Test
    void everyManualChangeNamesTheManager() throws Exception {
        changeStock("purchase", "{\"quantity\":5,\"reason\":\"Morning delivery\"}");
        changeStock("return", "{\"quantity\":1,\"reason\":\"Wrong size\"}");
        changeStock("damage", "{\"quantity\":1,\"reason\":\"Dropped\"}");
        changeStock("adjust", "{\"targetQuantity\":20,\"reason\":\"Recount\"}");

        assertEquals(List.of(StockTransactionType.PURCHASE, StockTransactionType.SUPPLIER_RETURN,
                        StockTransactionType.DAMAGE, StockTransactionType.ADJUSTMENT),
                history().stream().map(StockTransactionResponse::getType).toList());
        assertEquals(List.of(manager.getUsername(), manager.getUsername(), manager.getUsername(), manager.getUsername()), authors());
    }

    @Test
    void aSaleNamesTheBuyerEvenWhenRazorpayConfirmsItAndACancellationNamesWhoCancelled() throws Exception {
        TestFixtures.Customer customer = fixtures.customer();
        CustomerOrderResponse order = fixtures.order(customer, product, 2);

        // As the webhook does it: no one is signed in.
        paymentService.processWebhookPaymentCaptured(order.getPayment().getProviderOrderId(), "pay_" + order.getId());
        mockMvc.perform(post("/api/orders/" + order.getId() + "/cancel").with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk());

        assertEquals(List.of(customer.user().getUsername(), manager.getUsername()), authors());
    }

    @Test
    void theNameStaysAfterTheManagersAccountIsDeleted() throws Exception {
        changeStock("purchase", "{\"quantity\":5,\"reason\":\"Morning delivery\"}");

        int adminId = -1;
        String token = adminDeletionSecurityManager.createFinalAuthSession(adminId, manager.getId(), 5);
        userAccountService.confirmDeleteInventoryManager(adminId, manager.getId(), new AdminDeletionConfirmRequest(token));

        assertFalse(userAccountRepository.existsById(manager.getId()));
        assertEquals(List.of(manager.getUsername()), authors());
    }

    @Test
    void theHistoryCanBeSearchedByNameAndOlderChangesHaveNone() throws Exception {
        changeStock("purchase", "{\"quantity\":5,\"reason\":\"Morning delivery\"}");

        mockMvc.perform(get("/api/stock-transactions").param("q", manager.getUsername().toUpperCase())
                        .with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].changedBy").value(manager.getUsername()));

        // As a row from before V8 looks.
        jdbcTemplate.update("UPDATE stock_transaction SET changed_by = NULL WHERE id = ?", history().getFirst().getId());

        mockMvc.perform(get("/api/stock-transactions").param("q", "morning delivery").param("productId", product.getId().toString())
                        .with(user(new CustomUserDetails(manager))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].changedBy").isEmpty());
    }
}
