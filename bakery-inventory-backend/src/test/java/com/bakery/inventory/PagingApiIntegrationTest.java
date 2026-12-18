package com.bakery.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The HTTP contract of paged lists: response shape, size cap and rejected sort fields. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PagingApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pagedListReturnsContentAndPageMetadata() throws Exception {
        mockMvc.perform(get("/api/products").param("size", "2").param("sort", "name,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements").isNumber())
                .andExpect(jsonPath("$.page.totalPages").isNumber());
    }

    @Test
    void pageSizeIsCappedAtOneHundred() throws Exception {
        mockMvc.perform(get("/api/products").param("size", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(100));
    }

    @Test
    void sortingByAFieldTheEndpointDoesNotOfferIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/products").param("sort", "supplier.email"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ownOrdersNeedASignedInUser() throws Exception {
        mockMvc.perform(get("/api/orders/me"))
                .andExpect(status().isUnauthorized());
    }
}
