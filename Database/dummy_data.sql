USE bakery_inventory;

-- Run this after the backend has started once, so Flyway (V1-V9) has created the schema.
-- Short-lived data (OTP codes, pending sign-ups, refresh tokens, rate limits) lives in Redis,
-- so there is nothing to seed for it here.
--
-- All timestamps are UTC, as the app stores them since V6 (India time minus 5:30).
-- The session time zone is set to UTC so column defaults (CURRENT_TIMESTAMP) are UTC too.
SET time_zone = '+00:00';


-- =========================================================
-- CLEAN EXISTING DATA
-- =========================================================
-- Clears every table first, so this file can be run again.
-- Execute only against your dummy/test database.

SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE stock_transaction;
TRUNCATE TABLE stock_batch;
TRUNCATE TABLE payment;
TRUNCATE TABLE order_item;
TRUNCATE TABLE customer_order;
TRUNCATE TABLE product_image;
TRUNCATE TABLE inventory;
TRUNCATE TABLE product;
TRUNCATE TABLE supplier;
TRUNCATE TABLE category;
TRUNCATE TABLE saved_address;
TRUNCATE TABLE user_account;
TRUNCATE TABLE role;

SET FOREIGN_KEY_CHECKS = 1;


-- =========================================================
-- 1. ROLES
-- =========================================================

INSERT INTO role (id, name)
VALUES
    (1, 'ADMIN'),
    (2, 'INVENTORY_MANAGER'),
    (3, 'CUSTOMER');


-- =========================================================
-- 2. USER ACCOUNTS
-- =========================================================
-- Four users: one per role, plus 'ghost', an inventory manager whose email
-- was never verified (email_verified = FALSE).
--
-- Made-up passwords, for a local database only:
--
-- admin   -> sample-admin
-- fragy   -> sample-customer
-- chahak  -> sample-manager
-- ghost   -> sample-ghost (can't sign in until the email is verified)
--
-- The example.com addresses can't receive mail. To get one-time codes or order emails for an
-- account, change its email to your own after loading, without committing it:
--   UPDATE user_account SET email = '<your address>' WHERE username = 'fragy';
--
-- Hashes are BCrypt.

INSERT INTO user_account
    (
        id,
        username,
        password_hash,
        email,
        email_verified,
        is_active,
        role_id
    )
VALUES
    (
        1,
        'admin',
        '$2a$10$MqJVilDad/8lnnJr41XmP.TpgsyXpGa8Hz4XE0Sg4MEHGd.ouxq5q',
        'admin@example.com',
        TRUE,
        TRUE,
        1
    ),
    (
        2,
        'fragy',
        '$2a$10$Mg7YtOXCNMqXcSG/fbv0L.q1Zc/T3WnX0vydZUKbxplzyYICzJPO.',
        'fragy@example.com',
        TRUE,
        TRUE,
        3
    ),
    (
        3,
        'chahak',
        '$2a$10$IarWYlhLUo2uPT7s0jlN5uy3Ne3RW1Q/elehsNdkJbu4cSsVGUTOO',
        'chahak@example.com',
        TRUE,
        TRUE,
        2
    ),
    (
        4,
        'ghost',
        '$2a$10$acYEHiZiufSnFYhrhakgC.xKco7RrJgUpNkwk8O/nsbHPDHk/MfkO',
        'ghost@example.com',
        FALSE,
        TRUE,
        2
    );


-- =========================================================
-- 3. SAVED ADDRESSES
-- =========================================================
-- Two addresses for the single customer.
-- This lets you test default/non-default address behaviour.

INSERT INTO saved_address
    (
        id,
        user_id,
        label,
        address_line,
        landmark,
        city,
        state,
        postal_code,
        latitude,
        longitude,
        place_id,
        is_default
    )
VALUES
    (
        1,
        2,
        'Home',
        '42, 5th Main Road, Indiranagar',
        'Near 100 Feet Road',
        'Bengaluru',
        'Karnataka',
        '560038',
        12.97189100,
        77.64115100,
        'ChIJ_test_indiranagar',
        TRUE
    ),
    (
        2,
        2,
        'Work',
        '18, Residency Road',
        'Near Brigade Road',
        'Bengaluru',
        'Karnataka',
        '560025',
        12.96980700,
        77.59517100,
        'ChIJ_test_residencyroad',
        FALSE
    );


-- =========================================================
-- 4. CATEGORIES
-- =========================================================

INSERT INTO category (id, name)
VALUES
    (1, 'Cakes'),
    (2, 'Pastries'),
    (3, 'Breads'),
    (4, 'Cookies'),
    (5, 'Donuts'),
    (6, 'Muffins'),
    (7, 'Desserts'),
    (8, 'Snacks');


-- =========================================================
-- 5. SUPPLIERS
-- =========================================================
-- Includes suppliers with missing optional fields
-- to test validation/display edge cases.

INSERT INTO supplier
    (
        id,
        name,
        email,
        phone,
        address,
        is_active
    )
VALUES
    (
        1,
        'Fresh Ingredients Ltd.',
        'contact@freshingredients.com',
        '9876500001',
        'Bengaluru, Karnataka',
        TRUE
    ),
    (
        2,
        'BakePro Supplies',
        'sales@bakepro.com',
        '9876500002',
        'Mumbai, Maharashtra',
        TRUE
    ),
    (
        3,
        'Golden Grain Foods',
        'info@goldengrain.com',
        '9876500003',
        'Delhi, India',
        TRUE
    ),
    (
        4,
        'Sweet Source Pvt Ltd',
        NULL,
        '9876500004',
        'Pune, Maharashtra',
        TRUE
    ),
    (
        5,
        'DairyFresh Suppliers',
        'sales@dairyfresh.com',
        NULL,
        'Hyderabad, Telangana',
        TRUE
    ),
    (
        6,
        'Old Bakery Supplies',
        NULL,
        NULL,
        NULL,
        FALSE
    );


-- =========================================================
-- 6. PRODUCTS
-- =========================================================
-- 10 products, one for each photo in dummy_images/products.
--
-- Image mapping:
--
-- 1  apple-tart.jpg
-- 2  blueberry-muffin.jpg
-- 3  butter-cookies.jpg
-- 4  butter-croissant.jpg
-- 5  chocolate-brownie.jpg
-- 6  chocolate-cake.jpg
-- 7  cinnamon-bun.jpg
-- 8  glazed-donut.jpg
-- 9  red-velvet-cake.jpg
-- 10 sourdough-bread.jpg

INSERT INTO product
    (
        id,
        name,
        description,
        price,
        category_id,
        supplier_id,
        is_active
    )
VALUES
    (
        1,
        'Apple Tart',
        'Buttery pastry filled with cinnamon-spiced apples.',
        320.00,
        2,
        2,
        TRUE
    ),
    (
        2,
        'Blueberry Muffin',
        'Soft vanilla muffin packed with blueberries.',
        150.00,
        6,
        5,
        TRUE
    ),
    (
        3,
        'Butter Cookies',
        'Crispy, rich butter cookies baked until golden.',
        250.00,
        4,
        4,
        TRUE
    ),
    (
        4,
        'Butter Croissant',
        'Flaky French-style croissant made with premium butter.',
        120.00,
        2,
        2,
        TRUE
    ),
    (
        5,
        'Chocolate Brownie',
        'Dense and fudgy chocolate brownie.',
        180.00,
        7,
        1,
        TRUE
    ),
    (
        6,
        'Chocolate Cake',
        'Rich chocolate sponge with chocolate frosting.',
        550.00,
        1,
        1,
        TRUE
    ),
    (
        7,
        'Cinnamon Bun',
        'Soft baked bun with cinnamon sugar filling.',
        140.00,
        8,
        3,
        TRUE
    ),
    (
        8,
        'Glazed Donut',
        'Classic donut covered with sweet glaze.',
        80.00,
        5,
        3,
        TRUE
    ),
    (
        9,
        'Red Velvet Cake',
        'Classic red velvet cake with cream cheese frosting.',
        650.00,
        1,
        4,
        FALSE
    ),
    (
        10,
        'Sourdough Bread',
        'Naturally fermented sourdough loaf with a crisp crust.',
        180.00,
        3,
        3,
        TRUE
    );


-- =========================================================
-- 7. INVENTORY
-- =========================================================
-- Deliberately covers:
--   Product 1  -> healthy stock
--   Product 2  -> healthy stock
--   Product 3  -> exactly minimum stock
--   Product 4  -> low stock
--   Product 5  -> out of stock
--   Product 6  -> healthy stock
--   Product 7  -> healthy stock
--   Product 8  -> low stock
--   Product 9  -> inactive product with remaining stock
--   Product 10 -> healthy stock

INSERT INTO inventory
    (
        id,
        product_id,
        quantity,
        minimum_stock
    )
VALUES
    (1,    1,  40, 10),
    (2,    2,  25, 10),
    (3,    3,  10, 10),
    (4,    4,   5, 10),
    (5,    5,   0,  5),
    (6,    6,  20,  5),
    (7,    7,  30, 10),
    (8,    8,   8, 10),
    (9,    9,  12,  5),
    (10,  10,  50, 10);

-- Batches: each product's batches add up to its inventory quantity.
-- Dates count from the day this file is run: the donuts are on their last day,
-- and 6 of the sourdough loaves expired yesterday.

INSERT INTO stock_batch
    (
        id,
        inventory_id,
        supplier_id,
        quantity,
        unit_cost,
        expires_on,
        received_at
    )
VALUES
    (1, 1, 2, 15, 70.00, CURDATE() + INTERVAL 3 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (2, 1, 2, 25, 70.00, CURDATE() + INTERVAL 12 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (3, 2, 5, 10, 55.00, CURDATE() + INTERVAL 2 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (4, 2, 5, 15, 55.00, CURDATE() + INTERVAL 8 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (5, 3, 4, 10, 90.00, CURDATE() + INTERVAL 45 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (6, 4, 2, 5, 45.00, CURDATE() + INTERVAL 1 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (7, 6, 1, 20, 260.00, CURDATE() + INTERVAL 5 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (8, 7, 3, 30, 50.00, CURDATE() + INTERVAL 4 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (9, 8, 3, 8, 25.00, CURDATE(), UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (10, 9, 4, 12, 310.00, CURDATE() + INTERVAL 6 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (11, 10, 3, 6, 65.00, CURDATE() - INTERVAL 1 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY),
    (12, 10, 3, 44, 65.00, CURDATE() + INTERVAL 5 DAY, UTC_TIMESTAMP() - INTERVAL 2 DAY);


-- =========================================================
-- 8. PRODUCT IMAGES
-- =========================================================
-- Each photo in dummy_images/products is used once.

INSERT INTO product_image
    (
        id,
        product_id,
        image_path,
        is_active
    )
VALUES
    (1,  1,  '/images/products/apple-tart.jpg',        TRUE),
    (2,  2,  '/images/products/blueberry-muffin.jpg',  TRUE),
    (3,  3,  '/images/products/butter-cookies.jpg',    TRUE),
    (4,  4,  '/images/products/butter-croissant.jpg',  TRUE),
    (5,  5,  '/images/products/chocolate-brownie.jpg',  TRUE),
    (6,  6,  '/images/products/chocolate-cake.jpg',    TRUE),
    (7,  7,  '/images/products/cinnamon-bun.jpg',      TRUE),
    (8,  8,  '/images/products/glazed-donut.jpg',     TRUE),
    (9,  9,  '/images/products/red-velvet-cake.jpg',   TRUE),
    (10, 10, '/images/products/sourdough-bread.jpg',   TRUE);


-- =========================================================
-- 9. CUSTOMER ORDERS
-- =========================================================
-- Orders cover every order status, including:
--   order 7: paid, then cancelled before baking -> payment REFUNDED, stock restored
--   order 8: checkout abandoned -> PENDING_PAYMENT; it held its stock only until
--            expires_at (15 minutes), so it has no stock movements
--
-- Customer = user_id 2
--
-- Totals are calculated from order items below.

INSERT INTO customer_order
    (
        id,
        user_id,
        saved_address_id,
        contact,
        delivery_address,
        delivery_landmark,
        delivery_city,
        delivery_state,
        delivery_postal_code,
        delivery_latitude,
        delivery_longitude,
        delivery_place_id,
        total_amount,
        order_status,
        created_at,
        updated_at
    )
VALUES
    (
        1,
        2,
        1,
        '9876543210',
        '42, 5th Main Road, Indiranagar',
        'Near 100 Feet Road',
        'Bengaluru',
        'Karnataka',
        '560038',
        12.97189100,
        77.64115100,
        'ChIJ_test_indiranagar',
        550.00,
        'DELIVERED',
        '2026-08-01 03:30:00',
        '2026-08-01 08:30:00'
    ),
    (
        2,
        2,
        2,
        '9876543210',
        '18, Residency Road',
        'Near Brigade Road',
        'Bengaluru',
        'Karnataka',
        '560025',
        12.96980700,
        77.59517100,
        'ChIJ_test_residencyroad',
        600.00,
        'READY',
        '2026-08-10 04:30:00',
        '2026-08-10 07:00:00'
    ),
    (
        3,
        2,
        1,
        '9876543210',
        '42, 5th Main Road, Indiranagar',
        'Near 100 Feet Road',
        'Bengaluru',
        'Karnataka',
        '560038',
        12.97189100,
        77.64115100,
        'ChIJ_test_indiranagar',
        320.00,
        'PROCESSING',
        '2026-08-20 05:30:00',
        '2026-08-20 06:00:00'
    ),
    (
        4,
        2,
        1,
        '9876543210',
        '42, 5th Main Road, Indiranagar',
        'Near 100 Feet Road',
        'Bengaluru',
        'Karnataka',
        '560038',
        12.97189100,
        77.64115100,
        'ChIJ_test_indiranagar',
        700.00,
        'READY',
        '2026-08-22 09:30:00',
        '2026-08-22 09:40:00'
    ),
    (
        5,
        2,
        NULL,
        '9876543210',
        '99, Temporary Delivery Road',
        NULL,
        'Bengaluru',
        'Karnataka',
        '560001',
        12.97800000,
        77.59000000,
        NULL,
        380.00,
        'PLACED',
        '2026-08-25 12:30:00',
        '2026-08-25 12:30:00'
    ),
    (
        6,
        2,
        2,
        '9876543210',
        '18, Residency Road',
        'Near Brigade Road',
        'Bengaluru',
        'Karnataka',
        '560025',
        12.96980700,
        77.59517100,
        'ChIJ_test_residencyroad',
        650.00,
        'CANCELLED',
        '2026-08-18 03:30:00',
        '2026-08-18 03:50:00'
    );

INSERT INTO customer_order
    (
        id,
        user_id,
        saved_address_id,
        contact,
        delivery_address,
        delivery_landmark,
        delivery_city,
        delivery_state,
        delivery_postal_code,
        delivery_latitude,
        delivery_longitude,
        delivery_place_id,
        total_amount,
        order_status,
        expires_at,
        created_at,
        updated_at
    )
VALUES
    (
        7,
        2,
        1,
        '9876543210',
        '42, 5th Main Road, Indiranagar',
        'Near 100 Feet Road',
        'Bengaluru',
        'Karnataka',
        '560038',
        12.97189100,
        77.64115100,
        'ChIJ_test_indiranagar',
        500.00,
        'CANCELLED',
        NULL,
        '2026-08-27 04:30:00',
        '2026-08-27 05:00:00'
    ),
    (
        8,
        2,
        2,
        '9876543210',
        '18, Residency Road',
        'Near Brigade Road',
        'Bengaluru',
        'Karnataka',
        '560025',
        12.96980700,
        77.59517100,
        'ChIJ_test_residencyroad',
        180.00,
        'PENDING_PAYMENT',
        '2026-08-28 14:45:00',
        '2026-08-28 14:30:00',
        '2026-08-28 14:30:00'
    );


-- =========================================================
-- 10. ORDER ITEMS
-- =========================================================

INSERT INTO order_item
    (
        id,
        order_id,
        product_id,
        quantity,
        unit_price,
        subtotal
    )
VALUES
    -- Order 1 = 550
    (1, 1, 6, 1, 550.00, 550.00),

    -- Order 2 = 600
    (2, 2, 4, 5, 120.00, 600.00),

    -- Order 3 = 320
    (3, 3, 1, 1, 320.00, 320.00),

    -- Order 4 = 700
    (4, 4, 7, 2, 140.00, 280.00),
    (5, 4, 5, 1, 180.00, 180.00),
    (6, 4, 8, 3, 80.00, 240.00),

    -- Order 5 = 380
    (7, 5, 2, 2, 150.00, 300.00),
    (8, 5, 8, 1, 80.00, 80.00),

    -- Order 6 = 650
    (9, 6, 9, 1, 650.00, 650.00),

    -- Order 7 = 500 (paid, then cancelled)
    (10, 7, 3, 2, 250.00, 500.00),

    -- Order 8 = 180 (checkout abandoned)
    (11, 8, 10, 1, 180.00, 180.00);


-- =========================================================
-- 11. PAYMENTS
-- =========================================================
-- Covers PAID, FAILED, REFUNDED and PENDING payments. A PAID payment always has
-- the Razorpay payment id and signature it was verified with.

INSERT INTO payment
    (
        id,
        order_id,
        payment_method,
        payment_status,
        provider,
        provider_order_id,
        provider_payment_id,
        provider_signature,
        amount,
        currency,
        created_at,
        updated_at
    )
VALUES
    (
        1,
        1,
        'NETBANKING',
        'PAID',
        'RAZORPAY',
        'order_dummy_0001',
        'pay_dummy_0001',
        'dummy_signature_0001',
        550.00,
        'INR',
        '2026-08-01 03:31:00',
        '2026-08-01 03:32:00'
    ),
    (
        2,
        2,
        'CREDIT_CARD',
        'PAID',
        'RAZORPAY',
        'order_dummy_0002',
        'pay_dummy_0002',
        'dummy_signature_0002',
        600.00,
        'INR',
        '2026-08-10 04:31:00',
        '2026-08-10 04:32:00'
    ),
    (
        3,
        3,
        'NETBANKING',
        'PAID',
        'RAZORPAY',
        'order_dummy_0003',
        'pay_dummy_0003',
        'dummy_signature_0003',
        320.00,
        'INR',
        '2026-08-20 05:31:00',
        '2026-08-20 05:32:00'
    ),
    (
        4,
        4,
        'DEBIT_CARD',
        'PAID',
        'RAZORPAY',
        'order_dummy_0004',
        'pay_dummy_0004',
        'dummy_signature_0004',
        700.00,
        'INR',
        '2026-08-22 09:31:00',
        '2026-08-22 09:32:00'
    ),
    (
        5,
        5,
        'NETBANKING',
        'PAID',
        'RAZORPAY',
        'order_dummy_0005',
        'pay_dummy_0005',
        'dummy_signature_0005',
        380.00,
        'INR',
        '2026-08-25 12:31:00',
        '2026-08-25 12:32:00'
    ),
    (
        6,
        6,
        'CREDIT_CARD',
        'FAILED',
        'RAZORPAY',
        'order_dummy_0006',
        NULL,
        NULL,
        650.00,
        'INR',
        '2026-08-18 03:31:00',
        '2026-08-18 03:33:00'
    ),
    (
        7,
        7,
        'NETBANKING',
        'REFUNDED',
        'RAZORPAY',
        'order_dummy_0007',
        'pay_dummy_0007',
        'dummy_signature_0007',
        500.00,
        'INR',
        '2026-08-27 04:31:00',
        '2026-08-27 05:10:00'
    ),
    (
        8,
        8,
        'CREDIT_CARD',
        'PENDING',
        'RAZORPAY',
        'order_dummy_0008',
        NULL,
        NULL,
        180.00,
        'INR',
        '2026-08-28 14:30:00',
        '2026-08-28 14:30:00'
    );


-- =========================================================
-- 12. STOCK TRANSACTIONS
-- =========================================================
-- Covers every transaction type (PURCHASE, SALE, SUPPLIER_RETURN, DAMAGE,
-- ADJUSTMENT, CANCEL) the way the app records them: a SALE per order item when
-- payment is confirmed, and a CANCEL per item when a paid order is cancelled.
-- Unpaid orders only hold stock (see customer_order.expires_at) and record nothing.
-- changed_by is the buyer for a sale and the signed-in user for everything else; the
-- first row has none, like changes made before V8.

INSERT INTO stock_transaction
    (
        id,
        inventory_id,
        type,
        quantity,
        reason,
        order_id,
        changed_by,
        created_at
    )
VALUES
    -- Chocolate Cake
    (
        1,
        6,
        'PURCHASE',
        30,
        'Initial chocolate cake stock',
        NULL,
        NULL,
        '2026-07-28 02:30:00'
    ),
    (
        2,
        6,
        'SALE',
        -1,
        'Customer order payment confirmed',
        1,
        'fragy',
        '2026-08-01 03:32:00'
    ),
    (
        3,
        6,
        'DAMAGE',
        -4,
        'Damaged during storage',
        NULL,
        'chahak',
        '2026-08-05 11:30:00'
    ),
    (
        4,
        6,
        'ADJUSTMENT',
        -5,
        'Physical stock count correction',
        NULL,
        'chahak',
        '2026-08-06 04:30:00'
    ),
    -- Butter Croissant
    (
        5,
        4,
        'PURCHASE',
        20,
        'Morning bakery delivery',
        NULL,
        'chahak',
        '2026-08-05 01:30:00'
    ),
    (
        6,
        4,
        'SALE',
        -5,
        'Customer order payment confirmed',
        2,
        'fragy',
        '2026-08-10 04:32:00'
    ),
    (
        7,
        4,
        'SUPPLIER_RETURN',
        -10,
        'Returned excess stock to supplier',
        NULL,
        'chahak',
        '2026-08-11 03:30:00'
    ),
    -- Blueberry Muffin
    (
        8,
        2,
        'PURCHASE',
        30,
        'Fresh muffin batch',
        NULL,
        'chahak',
        '2026-08-19 01:00:00'
    ),
    (
        9,
        2,
        'SALE',
        -2,
        'Customer order payment confirmed',
        5,
        'fragy',
        '2026-08-25 12:32:00'
    ),
    -- Red Velvet Cake (order 6's payment failed, so it never left stock)
    (
        10,
        9,
        'PURCHASE',
        15,
        'Red velvet cake production',
        NULL,
        'chahak',
        '2026-08-15 01:30:00'
    ),
    -- Order 3
    (
        11,
        1,
        'SALE',
        -1,
        'Customer order payment confirmed',
        3,
        'fragy',
        '2026-08-20 05:32:00'
    ),
    -- Order 4: one movement per order item
    (
        12,
        7,
        'SALE',
        -2,
        'Customer order payment confirmed',
        4,
        'fragy',
        '2026-08-22 09:32:00'
    ),
    (
        13,
        5,
        'SALE',
        -1,
        'Customer order payment confirmed',
        4,
        'fragy',
        '2026-08-22 09:32:00'
    ),
    (
        14,
        8,
        'SALE',
        -3,
        'Customer order payment confirmed',
        4,
        'fragy',
        '2026-08-22 09:32:00'
    ),
    -- Order 5: the donut line
    (
        15,
        8,
        'SALE',
        -1,
        'Customer order payment confirmed',
        5,
        'fragy',
        '2026-08-25 12:32:00'
    ),
    -- Order 7: sold when paid, restored when the paid order was cancelled
    (
        16,
        3,
        'SALE',
        -2,
        'Customer order payment confirmed',
        7,
        'fragy',
        '2026-08-27 04:31:00'
    ),
    (
        17,
        3,
        'CANCEL',
        2,
        'Paid order #7 cancelled',
        7,
        'fragy',
        '2026-08-27 05:00:00'
    );


-- =========================================================
-- 13. VERIFICATION
-- =========================================================
-- Quick sanity checks after seeding.

SELECT
    id,
    username,
    email,
    email_verified,
    is_active,
    role_id
FROM user_account
ORDER BY id;

SELECT
    p.id,
    p.name,
    p.price,
    p.is_active,
    i.quantity,
    i.minimum_stock
FROM product p
JOIN inventory i
    ON i.product_id = p.id
ORDER BY p.id;

SELECT
    co.id,
    co.total_amount,
    co.order_status,
    p.payment_status
FROM customer_order co
JOIN payment p
    ON p.order_id = co.id
ORDER BY co.id;