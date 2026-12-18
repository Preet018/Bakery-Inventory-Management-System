package com.bakery.inventory.service;

import com.bakery.inventory.dto.dashboard.DashboardStatsResponse;

public interface DashboardService {
    DashboardStatsResponse getStats();
}
