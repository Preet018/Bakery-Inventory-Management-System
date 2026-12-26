package com.bakery.inventory.dto.stocktransaction;

import com.bakery.inventory.entity.StockTransactionType;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * Optional filters for stock history, bound from query parameters; null means "any". Dates are inclusive UTC days.
 * {@code q} matches the transaction number, the product name, the reason or who made the change.
 */
public record StockTransactionFilter(
        Integer productId,
        Integer categoryId,
        Integer orderId,
        StockTransactionType type,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        String q
) {
}
