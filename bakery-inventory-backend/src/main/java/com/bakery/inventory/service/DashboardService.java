package com.bakery.inventory.service;

import com.bakery.inventory.dto.dashboard.DashboardStatsResponse;
import com.bakery.inventory.dto.dashboard.SalesReportResponse;
import com.bakery.inventory.dto.dashboard.WasteReportResponse;

public interface DashboardService {
    DashboardStatsResponse getStats();

    /** The last {@code days} days, today included. */
    SalesReportResponse getSales(int days);

    /** The last {@code days} days, today included. */
    WasteReportResponse getWaste(int days);
}
