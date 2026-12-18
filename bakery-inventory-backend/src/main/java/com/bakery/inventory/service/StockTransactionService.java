package com.bakery.inventory.service;

import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.dto.stocktransaction.StockTransactionResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StockTransactionService {
    Page<StockTransactionResponse> searchTransactions(StockTransactionFilter filter, Pageable pageable);
}
