package com.bakery.inventory.dto.inventory;

/**
 * Totals over every inventory row that matches the filters (not just one page): how many products are out,
 * low (excluding out) or fine, and how many units are on hand and still buyable.
 */
public record InventorySummaryResponse(
        long items,
        long outOfStock,
        long lowStock,
        long ok,
        long totalUnits,
        long availableUnits
) {
}
