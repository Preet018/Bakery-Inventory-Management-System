# Bakery Inventory Management System — ER Diagram

Entity–relationship model of the Flyway migrations V1–V9 in
[`db/migration`](../bakery-inventory-backend/src/main/resources/db/migration)
(MySQL, schema `bakery_inventory`; SQL snapshot in
[`db_bakery-inventory.sql`](db_bakery-inventory.sql)). 13 tables covering authentication, catalogue,
inventory, ordering and payments. All timestamps are stored in UTC.

Short-lived data lives in Redis, not MySQL: OTP codes, pending sign-ups, manager
deletion tokens, refresh tokens and session revocation, rate-limit counters and
Razorpay webhook de-duplication. That is why the old `otp_verification` and
`inventory_reservation` tables are gone (V3, V4).

---

## 1. Full ER Diagram

```mermaid
erDiagram
    role ||--o{ user_account : "grants"
    user_account ||--o{ saved_address : "saves"
    user_account ||--o{ customer_order : "places"
    saved_address |o--o{ customer_order : "snapshotted into"

    category ||--o{ product : "classifies"
    supplier ||--o{ product : "supplies"
    product ||--o| inventory : "stocked as"
    product ||--o{ product_image : "pictured by"

    customer_order ||--|{ order_item : "contains"
    product ||--o{ order_item : "ordered as"
    customer_order ||--o| payment : "paid by"


    inventory ||--o{ stock_batch : "made up of"
    supplier |o--o{ stock_batch : "delivered"
    inventory ||--o{ stock_transaction : "logs"
    stock_batch |o--o{ stock_transaction : "moved by"
    customer_order |o--o{ stock_transaction : "triggers"

    role {
        int id PK "AUTO_INCREMENT"
        varchar_30 name UK "NOT NULL — ADMIN / INVENTORY_MANAGER / CUSTOMER"
    }

    user_account {
        int id PK "AUTO_INCREMENT"
        varchar_50 username UK "NOT NULL"
        varchar_255 password_hash "NOT NULL"
        varchar_150 email UK "NULL only for accounts the owner deleted (V7)"
        boolean email_verified "NOT NULL, DEFAULT FALSE"
        boolean is_active "NOT NULL, DEFAULT TRUE"
        int role_id FK "NOT NULL — RESTRICT on delete"
    }

    saved_address {
        int id PK "AUTO_INCREMENT"
        int user_id FK "NOT NULL — CASCADE on delete"
        varchar_30 label "NOT NULL"
        varchar_255 address_line "NOT NULL"
        varchar_255 landmark "NULL"
        varchar_100 city "NOT NULL"
        varchar_100 state "NOT NULL"
        varchar_20 postal_code "NOT NULL"
        decimal_10_8 latitude "NOT NULL — CHECK -90..90"
        decimal_11_8 longitude "NOT NULL — CHECK -180..180"
        varchar_255 place_id "NULL — geocoder reference"
        boolean is_default "NOT NULL, DEFAULT FALSE"
        datetime created_at "NOT NULL, DEFAULT NOW"
        datetime updated_at "NOT NULL, ON UPDATE NOW"
    }

    category {
        int id PK "AUTO_INCREMENT"
        varchar_50 name UK "NOT NULL"
    }

    supplier {
        int id PK "AUTO_INCREMENT"
        varchar_100 name "NOT NULL"
        varchar_150 email "NULL"
        varchar_10 phone "NULL"
        varchar_255 address "NULL"
        boolean is_active "NOT NULL, DEFAULT TRUE"
    }

    product {
        int id PK "AUTO_INCREMENT"
        varchar_150 name "NOT NULL"
        text description "NULL"
        decimal_10_2 price "NOT NULL — CHECK >= 0"
        int category_id FK "NOT NULL — RESTRICT on delete"
        int supplier_id FK "NOT NULL — RESTRICT on delete"
        boolean is_active "NOT NULL, DEFAULT TRUE"
    }

    product_image {
        int id PK "AUTO_INCREMENT"
        int product_id FK "NOT NULL — CASCADE on delete"
        varchar_500 image_path "NOT NULL"
        boolean is_active "NOT NULL, DEFAULT TRUE"
    }

    inventory {
        int id PK "AUTO_INCREMENT"
        int product_id FK "NOT NULL, UNIQUE — one row per product"
        int quantity "NOT NULL, DEFAULT 0 — CHECK >= 0, sum of its batches"
        int minimum_stock "NOT NULL, DEFAULT 0 — CHECK >= 0, low-stock threshold"
    }

    customer_order {
        int id PK "AUTO_INCREMENT"
        int user_id FK "NOT NULL — RESTRICT on delete"
        int saved_address_id FK "NULL — SET NULL on delete"
        varchar_20 contact "NOT NULL"
        varchar_255 delivery_address "NOT NULL — snapshot"
        varchar_255 delivery_landmark "NULL"
        varchar_100 delivery_city "NOT NULL"
        varchar_100 delivery_state "NOT NULL"
        varchar_20 delivery_postal_code "NOT NULL"
        decimal_10_8 delivery_latitude "NOT NULL — CHECK -90..90"
        decimal_11_8 delivery_longitude "NOT NULL — CHECK -180..180"
        varchar_255 delivery_place_id "NULL"
        decimal_10_2 total_amount "NOT NULL — CHECK >= 0"
        varchar_30 order_status "NOT NULL — CHECK: 7 statuses"
        datetime expires_at "NULL — unpaid order holds stock until then"
        datetime created_at "NOT NULL, DEFAULT NOW"
        datetime updated_at "NOT NULL, ON UPDATE NOW"
    }

    order_item {
        int id PK "AUTO_INCREMENT"
        int order_id FK "NOT NULL — CASCADE on delete"
        int product_id FK "NOT NULL — RESTRICT on delete"
        int quantity "NOT NULL — CHECK > 0"
        decimal_10_2 unit_price "NOT NULL — CHECK >= 0, price at order time"
        decimal_10_2 subtotal "NOT NULL — CHECK >= 0"
    }

    payment {
        int id PK "AUTO_INCREMENT"
        int order_id FK "NOT NULL, UNIQUE — one payment per order"
        varchar_30 payment_method "NOT NULL — CHECK: 3 methods"
        varchar_30 payment_status "NOT NULL — CHECK: 5 statuses"
        varchar_50 provider "NOT NULL — e.g. Razorpay"
        varchar_100 provider_order_id "NULL — INDEXED"
        varchar_100 provider_payment_id "NULL"
        varchar_255 provider_signature "NULL — gateway verification"
        decimal_10_2 amount "NOT NULL — CHECK >= 0"
        varchar_10 currency "NOT NULL, DEFAULT INR"
        datetime created_at "NOT NULL, DEFAULT NOW"
        datetime updated_at "NOT NULL, ON UPDATE NOW"
    }

    stock_batch {
        int id PK "AUTO_INCREMENT"
        int inventory_id FK "NOT NULL — RESTRICT on delete"
        int supplier_id FK "NULL — RESTRICT on delete"
        int quantity "NOT NULL — CHECK >= 0, units left"
        decimal_10_2 unit_cost "NULL — CHECK >= 0"
        date expires_on "NULL — last day it can be sold"
        datetime received_at "NOT NULL"
    }

    stock_transaction {
        int id PK "AUTO_INCREMENT"
        int inventory_id FK "NOT NULL — RESTRICT on delete"
        int batch_id FK "NULL only for changes made before V9"
        varchar_30 type "NOT NULL — CHECK: 6 types"
        int quantity "NOT NULL — CHECK <> 0, signed movement"
        varchar_255 reason "NULL"
        int order_id FK "NULL — set only for order-driven moves"
        varchar_50 changed_by "NULL only for changes made before V8"
        datetime created_at "NOT NULL, DEFAULT NOW"
    }
```

---

## 2. Relationships at a Glance

| # | Parent | Child | Cardinality | FK column | ON DELETE | Notes |
|---|--------|-------|-------------|-----------|-----------|-------|
| 1 | `role` | `user_account` | 1 : N | `role_id` | RESTRICT | Every user has exactly one role |
| 2 | `user_account` | `saved_address` | 1 : N | `user_id` | CASCADE | Address book |
| 3 | `user_account` | `customer_order` | 1 : N | `user_id` | RESTRICT | Orders block user deletion |
| 4 | `saved_address` | `customer_order` | 0..1 : N | `saved_address_id` | SET NULL | Optional link; address is also copied into the order |
| 5 | `category` | `product` | 1 : N | `category_id` | RESTRICT | |
| 6 | `supplier` | `product` | 1 : N | `supplier_id` | RESTRICT | |
| 7 | `product` | `inventory` | 1 : 1 | `product_id` (UNIQUE) | RESTRICT | One stock row per product |
| 8 | `product` | `product_image` | 1 : N | `product_id` | CASCADE | Images die with the product |
| 9 | `customer_order` | `order_item` | 1 : N | `order_id` | CASCADE | Order lines |
| 10 | `product` | `order_item` | 1 : N | `product_id` | RESTRICT | |
| 11 | `customer_order` | `payment` | 1 : 1 | `order_id` (UNIQUE) | RESTRICT | `uk_payment_order` enforces one payment per order |
| 12 | `inventory` | `stock_transaction` | 1 : N | `inventory_id` | RESTRICT | Full stock movement ledger |
| 13 | `customer_order` | `stock_transaction` | 0..1 : N | `order_id` | RESTRICT | Nullable — manual adjustments have no order |
| 14 | `inventory` | `stock_batch` | 1 : N | `inventory_id` | RESTRICT | One row per delivery |
| 15 | `supplier` | `stock_batch` | 0..1 : N | `supplier_id` | RESTRICT | Nullable — may be unknown |
| 16 | `stock_batch` | `stock_transaction` | 0..1 : N | `batch_id` | RESTRICT | Which batch a movement touched |

`product` ↔ `customer_order` is effectively a many-to-many resolved by the
`order_item` junction table (which carries its own attributes: quantity,
unit price and subtotal).

All foreign keys use `ON UPDATE CASCADE`, except `fk_order_saved_address`
(`ON UPDATE RESTRICT`).

---

## 3. Enumerated Values (CHECK constraints)

| Table.column | Allowed values |
|---|---|
| `customer_order.order_status` | `PENDING_PAYMENT`, `PLACED`, `CONFIRMED`, `PROCESSING`, `READY`, `DELIVERED`, `CANCELLED` |
| `payment.payment_method` | `NETBANKING`, `CREDIT_CARD`, `DEBIT_CARD` |
| `payment.payment_status` | `PENDING`, `PAID`, `FAILED`, `REQUIRES_REFUND`, `REFUNDED` |
| `stock_transaction.type` | `PURCHASE`, `SALE`, `SUPPLIER_RETURN`, `DAMAGE`, `ADJUSTMENT`, `CANCEL` |
| `role.name` (seeded) | `ADMIN`, `INVENTORY_MANAGER`, `CUSTOMER` |

---

## 4. Functional Grouping

```mermaid
flowchart LR
    subgraph AUTH["Identity & Access"]
        role --> user_account
        user_account --> saved_address
    end

    subgraph CAT["Catalogue"]
        category --> product
        supplier --> product
        product --> product_image
    end

    subgraph STOCK["Inventory"]
        product --> inventory
        inventory --> stock_batch
        stock_batch --> stock_transaction
        inventory --> stock_transaction
    end

    subgraph ORD["Ordering & Payments"]
        customer_order --> order_item
        customer_order --> payment
    end

    user_account --> customer_order
    saved_address -.-> customer_order
    product --> order_item
    supplier -.-> stock_batch
    customer_order -.-> stock_transaction
```

---

## 5. Design Notes

- **Address snapshotting.** `customer_order` copies the full delivery address
  (line, city, state, postal code, lat/long, place id) instead of relying on
  `saved_address_id` alone. Editing or deleting a saved address therefore never
  rewrites the delivery details of a historical order — the FK just goes `NULL`.
- **Price snapshotting.** `order_item.unit_price` and `subtotal` freeze the price
  at order time, so later changes to `product.price` don't restate past orders.
- **Stock holds without a reservation table.** `inventory.quantity` is physical
  stock. An unpaid (`PENDING_PAYMENT`) order holds its `order_item` quantities
  until `customer_order.expires_at`; available stock is `quantity` minus
  expired units and those holds, summed under the inventory row lock at checkout. A hold ends by itself
  when the order is paid, cancelled or expires, so no job has to release it.
  `idx_customer_order_status_expires (order_status, expires_at)` serves the sum.
- **Batches with expiry.** Each delivery is a `stock_batch` row (V9).
  `inventory.quantity` stays as the total and always equals the sum of its
  batches; both change together under the inventory row lock. Sales take the
  earliest `expires_on` first and undated batches last. A batch stops being
  sellable the day after `expires_on` because queries compare the date, so no
  job has to mark it; its units stay in stock until they are written off. "Today"
  is the bakery's local day (`BAKERY_TIME_ZONE`). Stock from before V9 became one
  undated opening batch per product.
- **Cancellations return to their batch.** `stock_transaction.batch_id` records
  which batch each sale took from, so a cancelled order puts the units back
  there and they keep their real expiry date.
- **Auditability.** `stock_transaction` is an append-only ledger of every stock
  movement, with a signed `quantity` (`CHECK (quantity <> 0)`) and an optional
  `order_id` linking sales and cancellations back to their order. `changed_by`
  (V8) copies the username of whoever made the change — the buyer for a sale —
  so the name survives the admin deleting that manager's account.
- **UTC timestamps.** Every `created_at`, `updated_at` and `expires_at` is
  stored in UTC (V6 converted existing rows); the app reads and writes them as
  `Instant`s and the browser shows local time.
- **Account deletion.** Deleting your own account sets `is_active = FALSE` and
  clears `email` (allowed since V7), so the address stops identifying the person
  and can sign up again; orders and history stay linked to the account.
- **Soft deletes.** `user_account`, `supplier`, `product` and `product_image`
  carry `is_active` flags; combined with `ON DELETE RESTRICT` on the
  transactional paths, historical records stay intact.

---

## 6. Supporting Indexes

| Index | Table | Columns |
|---|---|---|
| `idx_payment_provider_order` | `payment` | `(provider_order_id)` |
| `idx_customer_order_user_status` | `customer_order` | `(user_id, order_status)` |
| `idx_customer_order_status_expires` | `customer_order` | `(order_status, expires_at)` |
| `idx_customer_order_created` | `customer_order` | `(created_at)` |
| `idx_customer_order_status_created` | `customer_order` | `(order_status, created_at)` |
| `idx_customer_order_user_created` | `customer_order` | `(user_id, created_at)` |
| `idx_stock_transaction_created` | `stock_transaction` | `(created_at)` |
| `idx_product_category_active` | `product` | `(category_id, is_active)` |
| `idx_stock_batch_inventory_expires` | `stock_batch` | `(inventory_id, expires_on)` |
| `idx_stock_batch_expires` | `stock_batch` | `(expires_on)` |

The `created_at` indexes and `idx_product_category_active` (V5) serve the paged, newest-first lists and the catalogue filter.
Unique keys (`username`, `email`, `role.name`, `category.name`,
`inventory.product_id`, `uk_payment_order`) and foreign-key indexes are created
with their tables.
