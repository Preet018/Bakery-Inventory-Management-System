package com.bakery.inventory.dto.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Stock recorded as damaged or written off from {@code from} to {@code to}, both included, and the stock at risk now.
 * Units from batches without a recorded cost can't be priced, so {@code cost} leaves them out and
 * {@code unitsWithoutCost} says how many there were.
 */
public record WasteReportResponse(
        LocalDate from,
        LocalDate to,
        BigDecimal cost,
        long units,
        long unitsWithoutCost,
        // Costliest first
        List<WastedProduct> topProducts,
        // In stock now but past their expiry date
        long expiredUnits,
        // In stock now with at most expiringWithinDays days left
        long expiringUnits,
        int expiringWithinDays
) {
    public record WastedProduct(Integer productId, String productName, long units, long unitsWithoutCost, BigDecimal cost) {
    }
}
