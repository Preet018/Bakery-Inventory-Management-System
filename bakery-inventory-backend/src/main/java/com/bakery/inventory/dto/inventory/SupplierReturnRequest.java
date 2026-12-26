package com.bakery.inventory.dto.inventory;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SupplierReturnRequest {

    // Quantity is explicitly the amount of stock being returned.
    @NotNull(message = "Return quantity is required")
    @Positive(message = "Return quantity must be greater than zero")
    private Integer quantity;

    @Size(max = 255, message = "Reason must not exceed 255 characters")
    private String reason;

    // Optional: the batch the units come from. Without it, the earliest expiry goes first.
    private Integer batchId;
}