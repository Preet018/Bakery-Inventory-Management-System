-- Who made each stock change. The username is copied rather than linked to
-- user_account, because the history has to keep the name after the admin deletes
-- an inventory manager's account. NULL means the change was made before this
-- was recorded.
ALTER TABLE stock_transaction
    ADD COLUMN changed_by VARCHAR(50) NULL AFTER order_id;
