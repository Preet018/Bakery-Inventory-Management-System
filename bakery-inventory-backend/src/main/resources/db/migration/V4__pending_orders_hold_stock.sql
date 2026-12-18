-- An unpaid order now holds its stock until expires_at, so the separate reservation table,
-- inventory.reserved_quantity and the cleanup job that expired reservations are no longer needed.

ALTER TABLE customer_order
    ADD COLUMN expires_at DATETIME NULL AFTER order_status;

-- Pending orders keep the deadline their reservations had; any without one count as expired.
UPDATE customer_order o
SET o.expires_at = (
    SELECT MAX(r.expires_at)
    FROM inventory_reservation r
    WHERE r.order_id = o.id
)
WHERE o.order_status = 'PENDING_PAYMENT';

UPDATE customer_order
SET expires_at = created_at
WHERE order_status = 'PENDING_PAYMENT'
  AND expires_at IS NULL;

CREATE INDEX idx_customer_order_status_expires ON customer_order(order_status, expires_at);

DROP TABLE inventory_reservation;

ALTER TABLE inventory DROP CHECK chk_inventory_reserved_not_greater_than_quantity;
ALTER TABLE inventory DROP CHECK chk_inventory_reserved_quantity;
ALTER TABLE inventory DROP COLUMN reserved_quantity;
