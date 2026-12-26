<div align="center">

<img src="bakery-inventory-frontend/src/assets/artisan-baecurry.png" alt="Artisan BaeCurry logo" width="220" />

# Artisan BaeCurry

### Bakery storefront and inventory management, in one system

A full-stack app where customers order fresh bakes online, inventory managers run stock and fulfilment,
and an admin manages the catalogue and staff. Stock can't be oversold: an unpaid checkout holds its
units, and every stock change is recorded.

<br />

![Java](https://img.shields.io/badge/Java-25-E76F00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-19-149ECA?style=for-the-badge&logo=react&logoColor=white)
![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=for-the-badge&logo=vite&logoColor=white)
<br />
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![Razorpay](https://img.shields.io/badge/Payments-Razorpay-0C2451?style=for-the-badge&logo=razorpay&logoColor=white)
![Tests](https://img.shields.io/badge/tests-253_passing-2EA44F?style=for-the-badge)

[Features](#-features) ·
[Engineering highlights](#-engineering-highlights) ·
[Architecture](#-architecture) ·
[Getting started](#-getting-started) ·
[API](#-api-overview) ·
[Testing](#-testing)

</div>

---

## ✨ Features

<table>
<tr>
<td width="33%" valign="top">

### 🛍️ Customers
- Browse the catalogue with search, category filters and live availability
- Cart that re-checks stock and prices against the server
- Sign up with an emailed one-time code
- Saved delivery addresses with a map pin
- Pay with Razorpay: credit card, debit card or net banking
- Order history with a progress tracker
- Cancel before baking starts, with an automatic refund for paid orders
- Emails when an order is confirmed, ready, or cancelled and refunded
- Reset password; delete account with an emailed code

</td>
<td width="33%" valign="top">

### 📦 Inventory managers
- Operations dashboard: order and stock health at a glance
- Move orders through **Placed → Confirmed → Preparing → Ready → Delivered**
- Stock in, adjust, record damage, return to supplier
- Stock kept in batches with expiry date, supplier and cost; see what expires soon and write it off
- Low-stock and out-of-stock alerts against a minimum level per product
- Waste report: what was damaged or written off, and what it cost
- Full stock history showing who made each change, searchable and filterable by type
- Supplier directory with activate / deactivate

</td>
<td width="33%" valign="top">

### 🛡️ Admin
- Overview of orders, inventory, categories and staff
- Sales report: revenue by day, best sellers and average order value
- Product catalogue with multi-image upload
- Category management
- Create, deactivate and reactivate inventory managers
- Deleting a manager needs a code emailed to the admin
- Sees every order; can cancel, but status changes stay with inventory managers

</td>
</tr>
</table>

---

## 🧠 Engineering highlights

<details open>
<summary><b>No overselling: unpaid checkouts hold stock</b></summary>
<br />

Starting checkout creates an order in `PENDING_PAYMENT` that holds its units for **15 minutes**.
Available stock is always *quantity − expired units − units held by unexpired unpaid orders*, worked out
while the inventory row is locked (`PESSIMISTIC_WRITE`). Paying turns the hold into a sale; an expired hold
simply stops counting, so no cleanup job is needed. The database runs at `READ COMMITTED`: a
concurrency test showed `REPEATABLE READ` let six buyers through for two units in stock.
</details>

<details>
<summary><b>Stock kept per delivery, earliest expiry sold first</b></summary>
<br />

- **Batches:** each delivery keeps its own expiry date, supplier and unit cost. Sales take the batch that
  expires first; a cancelled order puts its units back into the batches they came from.
- **Expiry:** a batch stops selling the day after its expiry date. Queries compare dates, so there is no
  nightly job that could fail to run. Expired units stay in stock until someone writes them off, which
  is recorded in the stock history.
- **One total:** `inventory.quantity` always equals the sum of its batches; both change in one place,
  under the same row lock.
</details>

<details>
<summary><b>Payments that stay consistent when something fails</b></summary>
<br />

- Razorpay signatures are verified on every callback and webhook.
- If a payment arrives for an order that can no longer be fulfilled, the order is cancelled and the
  refund is issued **after the database commit** (`@TransactionalEventListener(AFTER_COMMIT)`), so a
  rollback can never leave a refund without a matching record.
- The browser and the webhook often confirm the same payment at once. The payment and order rows are
  locked before they are read, so the second one sees the first one's result.
- Webhook events are de-duplicated in Redis, and failures return 500 so Razorpay retries.
  `refund.processed` marks the payment `REFUNDED`.
- Order emails go out after the commit and on another thread, so a slow or broken mail server can't
  delay or undo an order.
</details>

<details>
<summary><b>Short-lived auth state lives in Redis</b></summary>
<br />

- **One-time codes:** issued by an atomic Lua script with a 60-second resend cooldown. Each code
  expires after 5 minutes and is deleted after a correct guess or the 5th wrong one.
- **Pending sign-ups:** held in Redis for 30 minutes until the email is verified, so no half-created
  accounts reach MySQL.
- **Rate limits:** on login, code verification, code sending and password change.
</details>

<details>
<summary><b>Sessions: short access tokens, rotating refresh tokens</b></summary>
<br />

- **Access tokens:** 15-minute JWTs.
- **Refresh tokens:** live in an `httpOnly`, `SameSite=Strict` cookie scoped to `/api/auth`. They are
  stored hashed and are **single-use**: each refresh swaps the token.
- **Logout:** revokes the current token. Changing a password, deleting an account, or deactivating or
  removing a manager signs that user out on every device.
- **Frontend:** renews the access token shortly before it expires, and retries a rejected request
  once. Parallel requests share a single renewal.
</details>

<details>
<summary><b>Fast lists: no N+1 queries, real pagination</b></summary>
<br />

- **Fetching:** fetch joins, batch fetching and `open-in-view=false`. Integration tests count SQL
  statements with Hibernate statistics, so an N+1 regression fails the build.
- **Pagination:** every list endpoint is paged (max 100 rows) with a per-endpoint sort whitelist, and
  searching and filtering run in the database.
- **Dashboards:** use count queries instead of loading every row.
</details>

<details>
<summary><b>Roles enforced on the server</b></summary>
<br />

- **Access rules:** each endpoint declares its access with a role annotation (`@Access.Admin`,
  `@Access.Staff`, `@Access.InventoryManager`, …), checked by Spring method security. An integration
  test checks what each role can and can't reach.
- **Admin account:** exactly one exists, created at first start from environment variables. The app
  refuses to start if there are two.
</details>

<details>
<summary><b>Clean data layer</b></summary>
<br />

- **Schema:** versioned with **Flyway** (V1 to V9), with Hibernate set to `validate` only.
- **Timestamps:** stored as UTC `Instant`s, with an injected `Clock` for testable time.
- **Temporary data:** no temporary tables and no scheduled cleanup jobs; short-lived state lives in
  Redis with TTLs.
</details>

---

## 🏗️ Architecture

```mermaid
flowchart LR
    subgraph Browser
        UI["React 19 + Vite<br/>storefront & back office"]
    end

    subgraph Backend["Spring Boot 4.1 · Java 25"]
        SEC["Spring Security<br/>JWT + role annotations"]
        API["REST controllers<br/>paged lists, filters"]
        SVC["Services<br/>orders · stock holds · payments · OTP"]
    end

    DB[("MySQL 8<br/>Flyway migrations")]
    REDIS[("Redis 7<br/>OTPs · refresh tokens · rate limits")]
    RZP["Razorpay"]
    SMTP["SMTP<br/>one-time codes"]

    UI -- "HTTPS + JSON<br/>refresh cookie" --> SEC --> API --> SVC
    SVC --> DB
    SVC --> REDIS
    SVC -- "orders, refunds" --> RZP
    RZP -- "webhooks" --> API
    SVC -- "async email" --> SMTP
```

### Order lifecycle

```mermaid
flowchart LR
    PP["PENDING_PAYMENT<br/><i>stock held 15 min</i>"] -->|paid| PL[PLACED] --> CO[CONFIRMED] --> PR[PROCESSING] --> RD[READY] --> DE([DELIVERED])
    PP -.->|payment failed or cancelled| CA([CANCELLED])
    PL -.->|cancel: refund + restock| CA
    CO -.->|cancel: refund + restock| CA
```

---

## 🧰 Tech stack

| Layer | Technology |
|---|---|
| **Frontend** | React 19, React Router 7, Axios, Vite 8, Lucide icons, Oxlint |
| **Backend** | Java 25, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, Mail) |
| **Auth** | JWT (jjwt 0.13), BCrypt, httpOnly refresh-token cookie |
| **Data** | MySQL 8, Flyway, Hibernate |
| **Cache / temporary state** | Redis 7 (one-time codes, refresh tokens, rate limits, webhook de-duplication) |
| **Payments** | Razorpay Checkout, signature verification and webhooks |
| **Maps** | Google Maps Places, for picking delivery addresses |
| **Testing** | JUnit 5, Spring Boot Test, MockMvc, Mockito, Vitest, React Testing Library |

---

## 🚀 Getting started

### Prerequisites

- **Java 25** (the Maven wrapper is included)
- **Node.js 20.19+ or 22.12+** and npm (required by Vite 8)
- **MySQL 8** running locally
- **Docker**, to run Redis (or any Redis 7 on `localhost:6379`)
- A **Razorpay** test account, an **SMTP** account (e.g. a Gmail app password) and a
  **Google Maps** API key

### 1. Clone and start Redis

```bash
git clone https://github.com/Preet018/Bakery-Inventory-Management-System.git
cd Bakery-Inventory-Management-System
docker compose up -d        # starts Redis only
```

### 2. Run the backend

```bash
cd bakery-inventory-backend
cp .env.example .env        # then fill in the values (see Configuration)
./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run
```

The API starts on **http://localhost:8080**. On first start, Flyway creates the schema in
`bakery_inventory`, and the admin account is created from `ADMIN_USERNAME`, `ADMIN_EMAIL` and
`ADMIN_PASSWORD`.

### 3. Run the frontend

```bash
cd bakery-inventory-frontend
cp .env.example .env        # add your Razorpay key id and Google Maps key
npm install
npm run dev
```

Open **http://localhost:5173**. Customers can sign up from the storefront; the admin signs in at
`/login/admin` and creates inventory managers from **Users**.

<details>
<summary><b>Optional: load sample data</b></summary>
<br />

`Database/dummy_data.sql` fills the database with sample users, categories, suppliers, products,
stock, orders and stock history. It **truncates every table first, user accounts included**; the
sample accounts and their made-up passwords are listed in the file. Their `example.com` addresses
can't receive mail; the file shows how to use your own. Use it only on a development database, after
the backend has started once (so Flyway has created the schema). Then copy the sample product photos
into the backend's upload folder:

```bash
mysql -u <user> -p < Database/dummy_data.sql
mkdir -p bakery-inventory-backend/uploads/images/products
cp dummy_images/products/* bakery-inventory-backend/uploads/images/products/
```

The schema is documented in [`Database/ER_DIAGRAM.md`](Database/ER_DIAGRAM.md), with a generated
SQL snapshot in [`Database/db_bakery-inventory.sql`](Database/db_bakery-inventory.sql) (for reading;
the backend creates the real schema through Flyway).
</details>

<details>
<summary><b>Resetting the development database</b></summary>
<br />

Let Flyway build the schema; never create the tables yourself.

1. Stop the backend, then drop the database:
   ```bash
   mysql -u <user> -p -e "DROP DATABASE bakery_inventory;"
   ```
2. Start the backend once. Flyway recreates `bakery_inventory` and applies every migration (V1–V9),
   and the admin account is created from `ADMIN_USERNAME`, `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
3. Optionally load the sample data (see above):
   ```bash
   mysql -u <user> -p < Database/dummy_data.sql
   ```
   This replaces the admin account with the sample one listed in the file.

> [!WARNING]
> Don't build the database with `Database/db_bakery-inventory.sql`. Flyway would find tables with no
> migration history, treat them as the original V1 schema and fail while re-applying V2–V9
> (`Unknown table 'bakery_inventory.otp_verification'`). If that happens, follow the steps above.
</details>

---

## ⚙️ Configuration

The backend reads `bakery-inventory-backend/.env` automatically (operating-system environment
variables work too). See [`.env.example`](bakery-inventory-backend/.env.example).

| Variable | Required | Purpose |
|---|:---:|---|
| `DB_USERNAME`, `DB_PASSWORD` | ✅ | MySQL credentials |
| `DB_URL` | | JDBC URL; defaults to `localhost:3306/bakery_inventory` (created if missing) |
| `REDIS_HOST`, `REDIS_PORT` | | Defaults to `localhost:6379` |
| `JWT_SECRET` | ✅ | Base64-encoded signing key of at least 256 bits, e.g. `openssl rand -base64 64` |
| `JWT_EXPIRATION_MS` | | Access-token lifetime; default `900000` (15 min) |
| `ADMIN_USERNAME`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` | ✅ | Creates the single admin account on first start |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | ✅ | Razorpay API keys (use test mode locally) |
| `RAZORPAY_WEBHOOK_SECRET` | ✅ | Verifies webhooks sent to `POST /api/webhooks/razorpay` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | ✅ | SMTP for one-time codes and order emails |
| `BAKERY_TIME_ZONE` | | Decides which day it is for expiry dates; default `Asia/Kolkata` |
| `CORS_ALLOWED_ORIGINS` | | Comma-separated; defaults to `http://localhost:5173,http://127.0.0.1:5173` |
| `REFRESH_COOKIE_SECURE` | | `true` by default; browsers accept secure cookies on `localhost` |

Frontend (`bakery-inventory-frontend/.env`, see its [`.env.example`](bakery-inventory-frontend/.env.example)):

| Variable | Purpose |
|---|---|
| `VITE_API_BASE_URL` | Backend URL; defaults to `http://localhost:8080` |
| `VITE_RAZORPAY_KEY_ID` | Razorpay key id (fallback; the backend also returns it) |
| `VITE_GOOGLE_MAPS_API_KEY` | Address search and map picker |

---

## 📡 API overview

With the backend running, **[Swagger UI](http://localhost:8080/swagger-ui.html)** lists every endpoint and
lets you try it. For endpoints that need a signed-in user, call `POST /api/auth/login`, copy the
`accessToken` from the response, and paste it into **Authorize**. The raw OpenAPI document is at
`/v3/api-docs`.

All list endpoints are paged: `?page=0&size=20&sort=field,asc` (at most 100 per page). Responses use
`{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.

| Area | Endpoints | Who |
|---|---|---|
| **Auth** | `POST /api/auth/register` · `/verify` · `/resend-otp` · `/login` · `/refresh` · `/logout` · `/password-reset/otp` · `/change-password` · `/account-deletion/otp` · `DELETE /api/auth/account` | Public / signed-in |
| **Catalogue** | `GET /api/products?q=&categoryId=&active=&ids=` · `GET /api/products/{id}` · `GET /api/categories` | Public |
| | `POST`/`PUT`/`PATCH /api/products…` (with image upload) · `POST`/`PUT`/`DELETE /api/categories…` | Admin |
| **Orders** | `POST /api/orders` · `GET /api/orders/me` · `/api/addresses…` | Customer |
| | `GET /api/orders?q=&status=&userId=` · `GET /api/orders/status-counts` | Admin, inventory manager |
| | `PATCH /api/orders/{id}/status` | Inventory manager |
| | `GET /api/orders/{id}` · `POST /api/orders/{id}/cancel` | Order owner or staff |
| **Payments** | `GET /api/payments/order/{orderId}` · `POST /api/payments/{id}/verify` · `/fail` | Customer, admin |
| | `POST /api/webhooks/razorpay` | Razorpay (signed) |
| **Inventory** | `GET /api/inventory?q=&categoryId=&stock=OUT\|LOW\|OK` · `/summary` · `/low-stock` · `/out-of-stock` | Admin, inventory manager |
| | `GET /api/inventory/batches?q=&productId=&expiringWithin=` · `POST /api/inventory/batches/{batchId}/write-off` | Admin, inventory manager |
| | `POST /api/inventory/{productId}/purchase` · `/adjust` · `/damage` · `/return` · `PATCH …/minimum-stock` | Admin, inventory manager |
| **Stock history** | `GET /api/stock-transactions?q=&type=&productId=&categoryId=&orderId=&from=&to=` | Admin, inventory manager |
| **Suppliers** | `GET`/`POST`/`PUT`/`PATCH /api/suppliers…` (`?q=&active=`) | Admin, inventory manager |
| **Dashboard** | `GET /api/dashboard/stats` · `GET /api/dashboard/waste?days=` | Admin, inventory manager |
| | `GET /api/dashboard/sales?days=` | Admin |
| **Staff** | `/api/admin/inventory-managers…` (create, deactivate, reactivate, delete with emailed code) | Admin |

---

## 🧪 Testing

**Backend**

```bash
docker compose up -d                 # Redis
cd bakery-inventory-backend
./mvnw clean test
```

146 tests cover:
- checkout and stock holds, including a concurrent-buyers test
- stock batches: earliest expiry first, expired stock not sold, write-offs
- payments and refunds, including two confirmations or a cancellation at the same moment
- order emails, and that a broken mail server never affects an order
- sales and waste reports, counted on the bakery's own calendar day
- who made each stock change, even after their account is deleted
- sessions and token rotation
- what each role can and can't access
- query counts for every list
- pagination and filters
- Redis one-time codes and rate limits

Tests use a separate database, `bakery_inventory_test` (created automatically), and Redis database 15,
so your development data is untouched.

**Frontend**

```bash
cd bakery-inventory-frontend
npm test
```

107 tests cover the cart, session renewal, checkout and payment retries, delayed search, stock batches
and history, the sales and waste page, managing products, staff, orders and suppliers, and which pages
each role can open. They need Node.js 22.12+ but no backend. Other checks:
`npm run lint` and `npm run build`.

---

## 🗂️ Project structure

```text
.
├── bakery-inventory-backend/            Spring Boot API
│   ├── src/main/java/com/bakery/inventory/
│   │   ├── config/                      security, CORS, clock, admin account, uploads
│   │   ├── controller/                  REST endpoints (+ paging helpers)
│   │   ├── dto/                         request / response objects
│   │   ├── entity/                      JPA entities and enums
│   │   ├── exception/                   error types and global handler
│   │   ├── repository/                  Spring Data repositories and queries
│   │   ├── security/                    JWT, role annotations, token store, rate limiter
│   │   └── service/                     business logic
│   ├── src/main/resources/db/migration/ Flyway migrations V1–V9
│   └── src/test/                        unit and integration tests
├── bakery-inventory-frontend/           React + Vite app
│   └── src/
│       ├── api/                         Axios instance (auth header, session renewal)
│       ├── components/                  shared UI, and the dialogs and tables of the bigger pages
│       ├── context/                     auth and cart state
│       ├── hooks/                       storefront catalogue paging
│       ├── pages/                       public, customer, inventory and admin pages
│       ├── services/                    one module per API area
│       ├── styles/                      the stylesheet, one file per area
│       └── utils/                       errors, roles, paging and formatting helpers
├── Database/                            ER diagram and sample data
├── dummy_images/                        sample product photos
└── docker-compose.yml                   Redis for local development
```

---

<div align="center">

Built by **[Preet](https://github.com/Preet018)** with Spring Boot and React.

</div>
