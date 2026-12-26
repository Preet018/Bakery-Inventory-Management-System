package com.bakery.inventory.dto.inventory;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InventoryResponse {

    private Integer id;
    private Integer productId;
    private String productName;
    private Integer categoryId;
    private String categoryName;
    private Integer quantity;
    private Integer reservedQuantity;
    // On the shelf but past its expiry date, so not available
    private Integer expiredQuantity;
    private Integer availableQuantity;
    private Integer minimumStock;
    private Boolean lowStock;
}