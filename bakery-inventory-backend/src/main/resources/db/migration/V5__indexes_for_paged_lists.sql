-- Indexes for the filters and default sort orders of the paged list endpoints.

-- Staff order list: newest first, optionally filtered by status.
CREATE INDEX idx_customer_order_created ON customer_order(created_at);
CREATE INDEX idx_customer_order_status_created ON customer_order(order_status, created_at);

-- A customer's own orders, newest first.
CREATE INDEX idx_customer_order_user_created ON customer_order(user_id, created_at);

-- Stock history, newest first.
CREATE INDEX idx_stock_transaction_created ON stock_transaction(created_at);

-- Storefront: active products in a category.
CREATE INDEX idx_product_category_active ON product(category_id, is_active);
