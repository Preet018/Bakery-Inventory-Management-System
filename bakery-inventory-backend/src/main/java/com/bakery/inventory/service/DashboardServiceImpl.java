package com.bakery.inventory.service;

import com.bakery.inventory.dto.dashboard.DashboardStatsResponse;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.repository.CustomerOrderRepository;
import com.bakery.inventory.repository.InventoryRepository;
import com.bakery.inventory.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {
    private static final String INVENTORY_MANAGER_ROLE = "INVENTORY_MANAGER";

    // Only the totals of these pages are used.
    private static final Pageable COUNT_ONLY = PageRequest.of(0, 1);

    private final CustomerOrderRepository customerOrderRepository;
    private final InventoryRepository inventoryRepository;
    private final UserAccountRepository userAccountRepository;

    @Override
    @Transactional(readOnly = true)
    public DashboardStatsResponse getStats() {
        Map<OrderStatus, Long> ordersByStatus = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            ordersByStatus.put(status, 0L);
        }
        customerOrderRepository.countByStatus().forEach(row -> ordersByStatus.put(row.getStatus(), row.getCount()));

        LocalDateTime now = LocalDateTime.now();
        long outOfStock = inventoryRepository.findOutOfStock(now, COUNT_ONLY).getTotalElements();
        long lowOrOut = inventoryRepository.findLowStock(now, COUNT_ONLY).getTotalElements();

        return new DashboardStatsResponse(
                ordersByStatus,
                inventoryRepository.count(),
                lowOrOut - outOfStock,
                outOfStock,
                userAccountRepository.countByRole_Name(INVENTORY_MANAGER_ROLE),
                userAccountRepository.countByRole_NameAndIsActiveTrue(INVENTORY_MANAGER_ROLE)
        );
    }
}
