package com.bakery.inventory.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pins who may call what. Role rules live on the controllers (@Access.*), so this is the one place
 * that shows the whole matrix and fails if an annotation goes missing.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccessRulesIntegrationTest {

    private static final String CATEGORY = "{\"name\":\"access-test\"}";
    private static final String STATUS = "{\"status\":\"CONFIRMED\"}";
    private static final String ORDER = """
            {"contact":"9876543210","savedAddressId":1,"paymentMethod":"CREDIT_CARD","items":[{"productId":1,"quantity":1}]}
            """;

    @Autowired
    private MockMvc mockMvc;

    private void expect(int status, RequestBuilder... requests) throws Exception {
        for (RequestBuilder request : requests) {
            mockMvc.perform(request).andExpect(status().is(status));
        }
    }

    private static RequestBuilder json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void catalogueIsPublicEverythingElseNeedsSignIn() throws Exception {
        expect(200, get("/api/products"), get("/api/categories"));
        expect(401,
                get("/api/inventory"), get("/api/inventory/batches"), get("/api/suppliers"), get("/api/stock-transactions"),
                get("/api/orders"), get("/api/orders/me"), get("/api/orders/1"),
                get("/api/addresses"), get("/api/payments/order/1"),
                get("/api/dashboard/stats"), get("/api/dashboard/sales"), get("/api/dashboard/waste"), get("/api/admin/inventory-managers"),
                json(post("/api/categories"), CATEGORY));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerIsKeptOutOfTheBackOffice() throws Exception {
        expect(403,
                get("/api/inventory"), get("/api/inventory/batches"), get("/api/suppliers"), get("/api/stock-transactions"),
                get("/api/orders"), get("/api/dashboard/stats"), get("/api/dashboard/sales"), get("/api/dashboard/waste"), get("/api/admin/inventory-managers"),
                json(post("/api/categories"), CATEGORY),
                json(patch("/api/orders/1/status"), STATUS),
                delete("/api/products/1/images/1"));
    }

    @Test
    @WithMockUser(roles = "INVENTORY_MANAGER")
    void inventoryManagerRunsStockAndFulfilmentOnly() throws Exception {
        expect(200, get("/api/inventory"), get("/api/inventory/batches"), get("/api/suppliers"), get("/api/stock-transactions"),
                get("/api/orders"), get("/api/dashboard/stats"), get("/api/dashboard/waste"));
        expect(403,
                get("/api/orders/me"), json(post("/api/orders"), ORDER), get("/api/dashboard/sales"),
                get("/api/payments/order/1"), get("/api/addresses"),
                get("/api/admin/inventory-managers"),
                json(post("/api/categories"), CATEGORY),
                delete("/api/products/1/images/1"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminManagesButDoesNotShopOrFulfil() throws Exception {
        expect(200, get("/api/admin/inventory-managers"), get("/api/orders"), get("/api/inventory"),
                get("/api/dashboard/stats"), get("/api/dashboard/sales"), get("/api/dashboard/waste"));
        expect(403,
                json(patch("/api/orders/1/status"), STATUS),
                json(post("/api/orders"), ORDER),
                get("/api/orders/me"), get("/api/addresses"));
    }
}
