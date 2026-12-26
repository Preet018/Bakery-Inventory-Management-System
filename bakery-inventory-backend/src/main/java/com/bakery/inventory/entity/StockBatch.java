package com.bakery.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One delivery of a product. The quantities of a product's batches always add up to its inventory quantity. */
@Entity
@Table(name = "stock_batch")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StockBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inventory_id", nullable = false, foreignKey = @ForeignKey(name = "fk_stock_batch_inventory"))
    private Inventory inventory;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id", foreignKey = @ForeignKey(name = "fk_stock_batch_supplier"))
    private Supplier supplier;

    // Units left, not units delivered.
    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_cost", precision = 10, scale = 2)
    private BigDecimal unitCost;

    // The last day it can be sold. Null means no expiry date is known.
    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    public boolean isSellableOn(LocalDate day) {
        return expiresOn == null || !expiresOn.isBefore(day);
    }
}
