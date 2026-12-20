package com.bakery.inventory.dto.inventory;

/** Where a product's available stock stands against its minimum: none left, at or below the minimum, or above it. */
public enum StockLevel {
    OUT,
    LOW,
    OK
}
