-- =========================================================
-- Artisan BaeCurry: database schema (reference snapshot)
-- =========================================================
-- GENERATED from the Flyway migrations V1-V9 in
-- bakery-inventory-backend/src/main/resources/db/migration, which are the
-- source of truth. Do not edit by hand; regenerate after adding a migration.
--
-- Use it to read or diff the schema. To set up a database for the app, do NOT
-- run this file: start the backend and Flyway creates and upgrades the schema
-- (running this first would make Flyway's later migrations fail).
--
-- 13 tables. Timestamps are UTC (V6). Short-lived data (OTP codes, pending
-- sign-ups, refresh tokens, rate limits, webhook de-duplication) lives in Redis.
-- See Database/ER_DIAGRAM.md for the diagram and design notes.

CREATE DATABASE IF NOT EXISTS bakery_inventory;

USE bakery_inventory;

-- =========================================================
-- 1. ROLE
-- =========================================================
-- Roles: ADMIN, INVENTORY_MANAGER, CUSTOMER (seeded below)

CREATE TABLE `role` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(30) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 2. USER_ACCOUNT
-- =========================================================
-- Accounts. email is NULL only for accounts their owner deleted (V7)

CREATE TABLE `user_account` (
  `id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(50) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `email` varchar(150) DEFAULT NULL,
  `email_verified` tinyint(1) NOT NULL DEFAULT '0',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `role_id` int NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `username` (`username`),
  UNIQUE KEY `email` (`email`),
  KEY `fk_user_role` (`role_id`),
  CONSTRAINT `fk_user_role` FOREIGN KEY (`role_id`) REFERENCES `role` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 3. SAVED_ADDRESS
-- =========================================================
-- A customer's delivery address book

CREATE TABLE `saved_address` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL,
  `label` varchar(30) NOT NULL,
  `address_line` varchar(255) NOT NULL,
  `landmark` varchar(255) DEFAULT NULL,
  `city` varchar(100) NOT NULL,
  `state` varchar(100) NOT NULL,
  `postal_code` varchar(20) NOT NULL,
  `latitude` decimal(10,8) NOT NULL,
  `longitude` decimal(11,8) NOT NULL,
  `place_id` varchar(255) DEFAULT NULL,
  `is_default` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `fk_saved_address_user` (`user_id`),
  CONSTRAINT `fk_saved_address_user` FOREIGN KEY (`user_id`) REFERENCES `user_account` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `chk_saved_address_latitude` CHECK (((`latitude` >= -(90)) and (`latitude` <= 90))),
  CONSTRAINT `chk_saved_address_longitude` CHECK (((`longitude` >= -(180)) and (`longitude` <= 180)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 4. CATEGORY
-- =========================================================
-- Product categories

CREATE TABLE `category` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 5. SUPPLIER
-- =========================================================
-- Suppliers; soft-deleted with is_active

CREATE TABLE `supplier` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `email` varchar(150) DEFAULT NULL,
  `phone` varchar(10) DEFAULT NULL,
  `address` varchar(255) DEFAULT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 6. PRODUCT
-- =========================================================
-- Catalogue items

CREATE TABLE `product` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(150) NOT NULL,
  `description` text,
  `price` decimal(10,2) NOT NULL,
  `category_id` int NOT NULL,
  `supplier_id` int NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  PRIMARY KEY (`id`),
  KEY `fk_product_supplier` (`supplier_id`),
  KEY `idx_product_category_active` (`category_id`,`is_active`),
  CONSTRAINT `fk_product_category` FOREIGN KEY (`category_id`) REFERENCES `category` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_product_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_product_price` CHECK ((`price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 7. PRODUCT_IMAGE
-- =========================================================
-- Product photos (files live in uploads/images/products)

CREATE TABLE `product_image` (
  `id` int NOT NULL AUTO_INCREMENT,
  `product_id` int NOT NULL,
  `image_path` varchar(500) NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  PRIMARY KEY (`id`),
  KEY `fk_product_image_product` (`product_id`),
  CONSTRAINT `fk_product_image_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 8. INVENTORY
-- =========================================================
-- One stock row per product. Available = quantity - units held by unexpired unpaid orders

CREATE TABLE `inventory` (
  `id` int NOT NULL AUTO_INCREMENT,
  `product_id` int NOT NULL,
  `quantity` int NOT NULL DEFAULT '0',
  `minimum_stock` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `product_id` (`product_id`),
  CONSTRAINT `fk_inventory_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_inventory_minimum_stock` CHECK ((`minimum_stock` >= 0)),
  CONSTRAINT `chk_inventory_quantity` CHECK ((`quantity` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 9. CUSTOMER_ORDER
-- =========================================================
-- Orders, with the delivery address copied in. An unpaid order (PENDING_PAYMENT) holds its stock until expires_at

CREATE TABLE `customer_order` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL,
  `saved_address_id` int DEFAULT NULL,
  `contact` varchar(20) NOT NULL,
  `delivery_address` varchar(255) NOT NULL,
  `delivery_landmark` varchar(255) DEFAULT NULL,
  `delivery_city` varchar(100) NOT NULL,
  `delivery_state` varchar(100) NOT NULL,
  `delivery_postal_code` varchar(20) NOT NULL,
  `delivery_latitude` decimal(10,8) NOT NULL,
  `delivery_longitude` decimal(11,8) NOT NULL,
  `delivery_place_id` varchar(255) DEFAULT NULL,
  `total_amount` decimal(10,2) NOT NULL,
  `order_status` varchar(30) NOT NULL,
  `expires_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `fk_order_saved_address` (`saved_address_id`),
  KEY `idx_customer_order_user_status` (`user_id`,`order_status`),
  KEY `idx_customer_order_status_expires` (`order_status`,`expires_at`),
  KEY `idx_customer_order_created` (`created_at`),
  KEY `idx_customer_order_status_created` (`order_status`,`created_at`),
  KEY `idx_customer_order_user_created` (`user_id`,`created_at`),
  CONSTRAINT `fk_order_saved_address` FOREIGN KEY (`saved_address_id`) REFERENCES `saved_address` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT `fk_order_user` FOREIGN KEY (`user_id`) REFERENCES `user_account` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_order_delivery_latitude` CHECK (((`delivery_latitude` >= -(90)) and (`delivery_latitude` <= 90))),
  CONSTRAINT `chk_order_delivery_longitude` CHECK (((`delivery_longitude` >= -(180)) and (`delivery_longitude` <= 180))),
  CONSTRAINT `chk_order_status` CHECK ((`order_status` in (_utf8mb4'PENDING_PAYMENT',_utf8mb4'PLACED',_utf8mb4'CONFIRMED',_utf8mb4'PROCESSING',_utf8mb4'READY',_utf8mb4'DELIVERED',_utf8mb4'CANCELLED'))),
  CONSTRAINT `chk_order_total` CHECK ((`total_amount` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 10. ORDER_ITEM
-- =========================================================
-- Order lines, with the price frozen at order time

CREATE TABLE `order_item` (
  `id` int NOT NULL AUTO_INCREMENT,
  `order_id` int NOT NULL,
  `product_id` int NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(10,2) NOT NULL,
  `subtotal` decimal(10,2) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_order_item_order` (`order_id`),
  KEY `fk_order_item_product` (`product_id`),
  CONSTRAINT `fk_order_item_order` FOREIGN KEY (`order_id`) REFERENCES `customer_order` (`id`) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_order_item_product` FOREIGN KEY (`product_id`) REFERENCES `product` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_order_item_quantity` CHECK ((`quantity` > 0)),
  CONSTRAINT `chk_order_item_subtotal` CHECK ((`subtotal` >= 0)),
  CONSTRAINT `chk_order_item_unit_price` CHECK ((`unit_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 11. PAYMENT
-- =========================================================
-- One Razorpay payment per order

CREATE TABLE `payment` (
  `id` int NOT NULL AUTO_INCREMENT,
  `order_id` int NOT NULL,
  `payment_method` varchar(30) NOT NULL,
  `payment_status` varchar(30) NOT NULL,
  `provider` varchar(50) NOT NULL,
  `provider_order_id` varchar(100) DEFAULT NULL,
  `provider_payment_id` varchar(100) DEFAULT NULL,
  `provider_signature` varchar(255) DEFAULT NULL,
  `amount` decimal(10,2) NOT NULL,
  `currency` varchar(10) NOT NULL DEFAULT 'INR',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_order` (`order_id`),
  KEY `idx_payment_provider_order` (`provider_order_id`),
  CONSTRAINT `fk_payment_order` FOREIGN KEY (`order_id`) REFERENCES `customer_order` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_payment_amount` CHECK ((`amount` >= 0)),
  CONSTRAINT `chk_payment_method` CHECK ((`payment_method` in (_utf8mb4'NETBANKING',_utf8mb4'CREDIT_CARD',_utf8mb4'DEBIT_CARD'))),
  CONSTRAINT `chk_payment_status` CHECK ((`payment_status` in (_utf8mb4'PENDING',_utf8mb4'PAID',_utf8mb4'FAILED',_utf8mb4'REQUIRES_REFUND',_utf8mb4'REFUNDED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 12. STOCK_BATCH
-- =========================================================
-- One delivery of a product; a product's batches add up to inventory.quantity

CREATE TABLE `stock_batch` (
  `id` int NOT NULL AUTO_INCREMENT,
  `inventory_id` int NOT NULL,
  `supplier_id` int DEFAULT NULL,
  `quantity` int NOT NULL,
  `unit_cost` decimal(10,2) DEFAULT NULL,
  `expires_on` date DEFAULT NULL,
  `received_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_stock_batch_supplier` (`supplier_id`),
  KEY `idx_stock_batch_inventory_expires` (`inventory_id`,`expires_on`),
  KEY `idx_stock_batch_expires` (`expires_on`),
  CONSTRAINT `fk_stock_batch_inventory` FOREIGN KEY (`inventory_id`) REFERENCES `inventory` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_stock_batch_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_stock_batch_quantity` CHECK ((`quantity` >= 0)),
  CONSTRAINT `chk_stock_batch_unit_cost` CHECK ((`unit_cost` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- 13. STOCK_TRANSACTION
-- =========================================================
-- Append-only ledger of every stock movement

CREATE TABLE `stock_transaction` (
  `id` int NOT NULL AUTO_INCREMENT,
  `inventory_id` int NOT NULL,
  `batch_id` int DEFAULT NULL,
  `type` varchar(30) NOT NULL,
  `quantity` int NOT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `order_id` int DEFAULT NULL,
  `changed_by` varchar(50) DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `fk_stock_transaction_inventory` (`inventory_id`),
  KEY `fk_stock_transaction_order` (`order_id`),
  KEY `idx_stock_transaction_created` (`created_at`),
  KEY `fk_stock_transaction_batch` (`batch_id`),
  CONSTRAINT `fk_stock_transaction_batch` FOREIGN KEY (`batch_id`) REFERENCES `stock_batch` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_stock_transaction_inventory` FOREIGN KEY (`inventory_id`) REFERENCES `inventory` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_stock_transaction_order` FOREIGN KEY (`order_id`) REFERENCES `customer_order` (`id`) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `chk_stock_transaction_quantity` CHECK ((`quantity` <> 0)),
  CONSTRAINT `chk_stock_transaction_type` CHECK ((`type` in (_utf8mb4'PURCHASE',_utf8mb4'SALE',_utf8mb4'SUPPLIER_RETURN',_utf8mb4'DAMAGE',_utf8mb4'ADJUSTMENT',_utf8mb4'CANCEL')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =========================================================
-- SEED: roles (inserted by V1)
-- =========================================================

INSERT INTO role (name)
VALUES
    ('ADMIN'),
    ('INVENTORY_MANAGER'),
    ('CUSTOMER');
