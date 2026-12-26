package com.bakery.inventory.service;

import com.bakery.inventory.dto.stocktransaction.StockTransactionFilter;
import com.bakery.inventory.dto.stocktransaction.StockTransactionResponse;
import com.bakery.inventory.entity.StockTransaction;
import com.bakery.inventory.repository.StockTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;


@Service
@RequiredArgsConstructor
public class StockTransactionServiceImpl implements StockTransactionService {
    private final StockTransactionRepository stockTransactionRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<StockTransactionResponse> searchTransactions(StockTransactionFilter filter, Pageable pageable) {
        return stockTransactionRepository.search(
                filter.productId(),
                filter.categoryId(),
                filter.orderId(),
                filter.type(),
                filter.from() == null ? null : filter.from().atStartOfDay(ZoneOffset.UTC).toInstant(),
                filter.to() == null ? null : filter.to().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                SearchText.text(filter.q()),
                SearchText.id(filter.q()),
                pageable
        ).map(this::mapToResponse);
    }

    private StockTransactionResponse mapToResponse(StockTransaction transaction) {

        return new StockTransactionResponse(
                transaction.getId(),
                transaction.getInventory().getId(),
                transaction.getInventory().getProduct().getId(),
                transaction.getBatch() != null ? transaction.getBatch().getId() : null,
                transaction.getInventory().getProduct().getName(),
                transaction.getOrder() != null ? transaction.getOrder().getId() : null,
                transaction.getType(),
                transaction.getQuantity(),
                transaction.getReason(),
                transaction.getChangedBy(),
                transaction.getCreatedAt()
        );
    }
}