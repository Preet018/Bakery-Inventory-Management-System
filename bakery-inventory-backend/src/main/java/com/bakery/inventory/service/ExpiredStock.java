package com.bakery.inventory.service;

import com.bakery.inventory.repository.StockBatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Units on the shelf past their expiry date. They stop counting as available by themselves the day after
 * they expire, so no job has to mark them; they stay in stock until someone writes them off.
 */
@Component
@RequiredArgsConstructor
public class ExpiredStock {

    private final StockBatchRepository stockBatchRepository;
    private final Clock clock;

    public Map<Integer, Integer> expiredByProduct(Collection<Integer> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }

        return stockBatchRepository.sumExpiredQuantities(productIds, LocalDate.now(clock))
                .stream()
                .collect(Collectors.toMap(
                        StockBatchRepository.ExpiredQuantity::getProductId,
                        expired -> expired.getQuantity().intValue()
                ));
    }

    public int expired(Integer productId) {
        return expiredByProduct(List.of(productId)).getOrDefault(productId, 0);
    }
}
