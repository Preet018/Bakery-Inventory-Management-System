package com.bakery.inventory.controller;

import com.bakery.inventory.exception.BadRequestException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

final class Paging {

    private Paging() {
    }

    /** Only listed fields may be sorted on; anything else would reach the query and fail as a 500. */
    static Pageable allowSortBy(Pageable pageable, String... fields) {
        Set<String> allowed = Set.of(fields);

        for (Sort.Order order : pageable.getSort()) {
            if (!allowed.contains(order.getProperty())) {
                throw new BadRequestException(
                        "Cannot sort by '" + order.getProperty() + "'. Allowed: " + String.join(", ", fields)
                );
            }
        }

        return pageable;
    }

    /** Blank search text means no filter. */
    static String search(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
