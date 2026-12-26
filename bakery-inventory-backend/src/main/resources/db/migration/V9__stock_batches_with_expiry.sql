-- Stock is now kept per delivery, so each batch can have its own expiry date, supplier and cost.
-- inventory.quantity stays the total on hand: it always equals the sum of its batches, and both are
-- changed together while the inventory row is locked.
CREATE TABLE stock_batch (
    id INT AUTO_INCREMENT PRIMARY KEY,
    inventory_id INT NOT NULL,
    supplier_id INT NULL,
    quantity INT NOT NULL,
    unit_cost DECIMAL(10,2) NULL,
    expires_on DATE NULL,
    received_at DATETIME NOT NULL,

    CONSTRAINT fk_stock_batch_inventory
        FOREIGN KEY (inventory_id)
        REFERENCES inventory(id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,

    CONSTRAINT fk_stock_batch_supplier
        FOREIGN KEY (supplier_id)
        REFERENCES supplier(id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,

    CONSTRAINT chk_stock_batch_quantity
        CHECK (quantity >= 0),

    CONSTRAINT chk_stock_batch_unit_cost
        CHECK (unit_cost >= 0)
);

-- Expired units per product, and the batches expiring soon across all products.
CREATE INDEX idx_stock_batch_inventory_expires ON stock_batch(inventory_id, expires_on);
CREATE INDEX idx_stock_batch_expires ON stock_batch(expires_on);

-- Stock already on the shelf becomes one opening batch per product. Its expiry, supplier and cost are unknown.
INSERT INTO stock_batch (inventory_id, quantity, received_at)
SELECT id, quantity, UTC_TIMESTAMP()
FROM inventory
WHERE quantity > 0;

-- Which batch each stock change touched, so a cancelled order goes back where it came from.
-- NULL for changes made before batches existed.
ALTER TABLE stock_transaction
    ADD COLUMN batch_id INT NULL AFTER inventory_id,
    ADD CONSTRAINT fk_stock_transaction_batch
        FOREIGN KEY (batch_id)
        REFERENCES stock_batch(id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE;
