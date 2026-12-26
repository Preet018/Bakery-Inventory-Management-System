package com.bakery.inventory.service;

import com.bakery.inventory.dto.dashboard.DashboardStatsResponse;
import com.bakery.inventory.dto.dashboard.SalesReportResponse;
import com.bakery.inventory.dto.dashboard.WasteReportResponse;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.entity.RoleName;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.OrderItemRepository;
import com.bakery.inventory.repository.StockBatchRepository;
import com.bakery.inventory.repository.StockTransactionRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    // Only the totals of these pages are used.
    private static final Pageable COUNT_ONLY = PageRequest.of(0, 1);

    private static final int TOP_PRODUCTS = 5;
    private static final int EXPIRING_WITHIN_DAYS = 3;

    private final CustomerOrderRepository customerOrderRepository;
    private final InventoryRepository inventoryRepository;
    private final UserAccountRepository userAccountRepository;
    private final OrderItemRepository orderItemRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final StockBatchRepository stockBatchRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsResponse getStats() {
        Map<OrderStatus, Long> ordersByStatus = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            ordersByStatus.put(status, 0L);
        }
        customerOrderRepository.countByStatus().forEach(row -> ordersByStatus.put(row.getStatus(), row.getCount()));

        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock);
        long outOfStock = inventoryRepository.findOutOfStock(now, today, COUNT_ONLY).getTotalElements();
        long lowOrOut = inventoryRepository.findLowStock(now, today, COUNT_ONLY).getTotalElements();

        return new DashboardStatsResponse(
                ordersByStatus,
                inventoryRepository.count(),
                lowOrOut - outOfStock,
                outOfStock,
                userAccountRepository.countByRole_Name(RoleName.INVENTORY_MANAGER.name()),
                userAccountRepository.countByRole_NameAndIsActiveTrue(RoleName.INVENTORY_MANAGER.name())
        );
    }

    @Override
    @Transactional(readOnly = true)
    public SalesReportResponse getSales(int days) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(days - 1L);
        Instant start = startOf(from);
        Instant end = startOf(today.plusDays(1));

        // Orders are stored in UTC, so they are grouped here, where the bakery's own calendar day is known.
        BigDecimal revenue = BigDecimal.ZERO;
        long orders = 0;
        Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
        Map<LocalDate, Long> ordersByDay = new HashMap<>();

        for (CustomerOrderRepository.Sale sale : customerOrderRepository.findSales(start, end)) {
            LocalDate day = LocalDate.ofInstant(sale.getCreatedAt(), clock.getZone());

            revenueByDay.merge(day, sale.getAmount(), BigDecimal::add);
            ordersByDay.merge(day, 1L, Long::sum);
            revenue = revenue.add(sale.getAmount());
            orders++;
        }

        List<SalesReportResponse.Day> daily = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            daily.add(new SalesReportResponse.Day(
                    day,
                    revenueByDay.getOrDefault(day, BigDecimal.ZERO),
                    ordersByDay.getOrDefault(day, 0L)
            ));
        }

        return new SalesReportResponse(
                from,
                today,
                revenue,
                orders,
                orders == 0 ? null : revenue.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP),
                daily,
                orderItemRepository.findBestSellers(start, end, Limit.of(TOP_PRODUCTS)).stream()
                        .map(row -> new SalesReportResponse.BestSeller(
                                row.getProductId(), row.getProductName(), row.getUnits(), row.getRevenue()))
                        .toList()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public WasteReportResponse getWaste(int days) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(days - 1L);

        BigDecimal cost = BigDecimal.ZERO;
        long units = 0, unitsWithoutCost = 0;

        // One row per product, so this stays small however long the period is.
        List<StockTransactionRepository.ProductWaste> waste =
                stockTransactionRepository.findWaste(startOf(from), startOf(today.plusDays(1)));

        for (StockTransactionRepository.ProductWaste row : waste) {
            cost = cost.add(row.getCost());
            units += row.getUnits();
            unitsWithoutCost += row.getUnitsWithoutCost();
        }

        StockBatchRepository.UnitsAtRisk atRisk =
                stockBatchRepository.sumUnitsAtRisk(today, today.plusDays(EXPIRING_WITHIN_DAYS));

        return new WasteReportResponse(
                from,
                today,
                cost,
                units,
                unitsWithoutCost,
                waste.stream()
                        .limit(TOP_PRODUCTS)
                        .map(row -> new WasteReportResponse.WastedProduct(
                                row.getProductId(), row.getProductName(), row.getUnits(), row.getUnitsWithoutCost(), row.getCost()))
                        .toList(),
                atRisk.getExpiredUnits(),
                atRisk.getExpiringUnits(),
                EXPIRING_WITHIN_DAYS
        );
    }

    /** Midnight at the bakery. */
    private Instant startOf(LocalDate day) {
        return day.atStartOfDay(clock.getZone()).toInstant();
    }
}
