package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.dashboard.DashboardStatsResponse;
import com.bakery.inventory.dto.dashboard.SalesReportResponse;
import com.bakery.inventory.dto.dashboard.WasteReportResponse;
import com.bakery.inventory.service.DashboardService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Access.Staff
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
@Validated
public class DashboardController {
    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public ResponseEntity<DashboardStatsResponse> getStats() {
        return ResponseEntity.ok(dashboardService.getStats());
    }

    /** Revenue is for the admin only, unlike the rest of this controller. */
    @Access.Admin
    @GetMapping("/sales")
    public ResponseEntity<SalesReportResponse> getSales(
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "days must be at least 1")
            @Max(value = 365, message = "days cannot be more than 365") int days) {
        return ResponseEntity.ok(dashboardService.getSales(days));
    }

    @GetMapping("/waste")
    public ResponseEntity<WasteReportResponse> getWaste(
            @RequestParam(defaultValue = "30") @Min(value = 1, message = "days must be at least 1")
            @Max(value = 365, message = "days cannot be more than 365") int days) {
        return ResponseEntity.ok(dashboardService.getWaste(days));
    }
}
