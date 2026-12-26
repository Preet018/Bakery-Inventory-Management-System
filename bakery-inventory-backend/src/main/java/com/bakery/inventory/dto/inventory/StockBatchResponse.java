package com.bakery.inventory.dto.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One delivery that still has units. {@code daysLeft} counts from today at the bakery: 0 means today is the last
 * day to sell it, negative means it has expired, null means it has no expiry date.
 */
public record StockBatchResponse(
        Integer id,
        Integer productId,
        String productName,
        Integer supplierId,
        String supplierName,
        Integer quantity,
        BigDecimal unitCost,
        LocalDate expiresOn,
        Long daysLeft,
        Instant receivedAt
) {
}
