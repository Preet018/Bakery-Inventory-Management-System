package com.bakery.inventory.service;

import com.bakery.inventory.entity.Inventory;
import com.bakery.inventory.repository.OrderItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Stock held by unpaid orders. A hold ends on its own when the order expires, is paid or is cancelled,
 * so nothing has to release it. To check availability safely, lock the inventory row first.
 */
@Component
@RequiredArgsConstructor
public class StockHolds {

    private final OrderItemRepository orderItemRepository;
    private final Clock clock;

    public Map<Integer, Integer> heldByProduct(Collection<Integer> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }

        return orderItemRepository.sumHeldQuantities(productIds, clock.instant())
                .stream()
                .collect(Collectors.toMap(
                        OrderItemRepository.HeldQuantity::getProductId,
                        held -> held.getQuantity().intValue()
                ));
    }

    public int held(Integer productId) {
        return heldByProduct(List.of(productId)).getOrDefault(productId, 0);
    }

    /** Units customers can buy: on the shelf, not expired and not held by someone else's unpaid order. */
    public static int available(Inventory inventory, int expired, int held) {
        return Math.max(0, inventory.getQuantity() - expired - held);
    }
}
