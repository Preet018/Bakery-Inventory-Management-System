package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.dto.stocktransaction.StockTransactionResponse;
import com.bakery.inventory.service.StockTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Access.Staff
@RequestMapping("/api/stock-transactions")
@RequiredArgsConstructor
public class StockTransactionController {
    private final StockTransactionService stockTransactionService;

    /**
     * e.g. ?productId=3&type=SALE&from=2026-12-01&to=2026-12-31&q=croissant&sort=productName&page=0&size=50.
     * {@code productName} is the one sort key that is not a field of the transaction itself.
     */
    @GetMapping
    public ResponseEntity<PagedModel<StockTransactionResponse>> searchTransactions(
            StockTransactionFilter filter,
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Pageable checked = Paging.allowSortBy(pageable, "id", "createdAt", "quantity", "type", "productName");

        return ResponseEntity.ok(new PagedModel<>(
                stockTransactionService.searchTransactions(filter, Paging.renameSort(checked, "productName", "inventory.product.name"))
        ));
    }
}
