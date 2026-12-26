package com.bakery.inventory.dto.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Sales from {@code from} to {@code to}, both included. An order counts on the day it was placed, and only while
 * its payment is kept: refunded orders, and those waiting for a refund, are left out.
 */
public record SalesReportResponse(
        LocalDate from,
        LocalDate to,
        BigDecimal revenue,
        long orders,
        // Null when there were no orders
        BigDecimal averageOrderValue,
        // One entry per day, days without orders included
        List<Day> days,
        // Most units sold first
        List<BestSeller> bestSellers
) {
    public record Day(LocalDate date, BigDecimal revenue, long orders) {
    }

    public record BestSeller(Integer productId, String productName, long units, BigDecimal revenue) {
    }
}
