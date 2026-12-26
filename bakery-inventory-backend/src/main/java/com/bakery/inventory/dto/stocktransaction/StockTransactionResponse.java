package com.bakery.inventory.dto.stocktransaction;

import com.bakery.inventory.entity.StockTransactionType;
import lombok.*;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StockTransactionResponse {
    private Integer id;
    private Integer inventoryId;
    private Integer productId;
    private Integer batchId;
    private String productName;
    private Integer orderId;
    private StockTransactionType type;
    private Integer quantity;
    private String reason;
    private String changedBy;
    private Instant createdAt;
}