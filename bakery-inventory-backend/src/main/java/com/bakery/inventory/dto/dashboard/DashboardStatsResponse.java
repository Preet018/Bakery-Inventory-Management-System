package com.bakery.inventory.dto.dashboard;

import com.bakery.inventory.entity.OrderStatus;

import java.util.Map;

/**
 * Counts for the admin and inventory-manager dashboards, computed with COUNT queries instead of
 * shipping every order and inventory row to the browser. Low stock excludes out-of-stock items.
 */
public record DashboardStatsResponse(
        Map<OrderStatus, Long> ordersByStatus,
        long inventoryItems,
        long lowStockItems,
        long outOfStockItems,
        long inventoryManagers,
        long activeInventoryManagers
) {
}
