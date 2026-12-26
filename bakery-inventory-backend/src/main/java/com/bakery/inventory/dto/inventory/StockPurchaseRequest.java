package com.bakery.inventory.dto.inventory;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StockPurchaseRequest {

    // Quantity is explicitly the amount of stock being purchased.
    @NotNull(message = "Purchase quantity is required")
    @Positive(message = "Purchase quantity must be greater than zero")
    private Integer quantity;

    @Size(max = 255, message = "Reason must not exceed 255 characters")
    private String reason;

    // The rest describes the delivery and is optional.
    private Integer supplierId;

    @PositiveOrZero(message = "Unit cost cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Unit cost must have at most 2 decimal places")
    private BigDecimal unitCost;

    // The last day it can be sold.
    private LocalDate expiresOn;
}