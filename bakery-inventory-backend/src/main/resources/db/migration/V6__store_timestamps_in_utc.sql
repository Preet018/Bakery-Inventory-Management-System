-- From now on every timestamp is written in UTC. Rows written before were in the MySQL server's local time
-- (the app and the database ran on the same machine), so they are shifted once. A server already on UTC,
-- or a fresh database, is left unchanged.

UPDATE customer_order
SET created_at = CONVERT_TZ(created_at, @@global.time_zone, '+00:00'),
    updated_at = CONVERT_TZ(updated_at, @@global.time_zone, '+00:00'),
    expires_at = CONVERT_TZ(expires_at, @@global.time_zone, '+00:00');

UPDATE payment
SET created_at = CONVERT_TZ(created_at, @@global.time_zone, '+00:00'),
    updated_at = CONVERT_TZ(updated_at, @@global.time_zone, '+00:00');

UPDATE saved_address
SET created_at = CONVERT_TZ(created_at, @@global.time_zone, '+00:00'),
    updated_at = CONVERT_TZ(updated_at, @@global.time_zone, '+00:00');

UPDATE stock_transaction
SET created_at = CONVERT_TZ(created_at, @@global.time_zone, '+00:00');
