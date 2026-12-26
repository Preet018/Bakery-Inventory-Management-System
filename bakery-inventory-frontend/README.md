<div align="center">

<img src="src/assets/artisan-baecurry.png" alt="Artisan BaeCurry logo" width="80" />

# Artisan BaeCurry · Frontend

The React app for [Artisan BaeCurry](../README.md): the customer storefront and the back office for
inventory managers and the admin.

![React](https://img.shields.io/badge/React-19-149ECA?style=for-the-badge&logo=react&logoColor=white)
![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=for-the-badge&logo=vite&logoColor=white)
![React Router](https://img.shields.io/badge/React_Router-7-CA4245?style=for-the-badge&logo=reactrouter&logoColor=white)
![Axios](https://img.shields.io/badge/Axios-1-5A29E4?style=for-the-badge&logo=axios&logoColor=white)

</div>

It talks to the Spring Boot API in [`bakery-inventory-backend`](../bakery-inventory-backend).
Also uses Lucide icons, Oxlint for linting, and Vitest with React Testing Library for tests.

---

## Getting started

**Requirements**
- Node.js 20.19+ or 22.12+ (required by Vite 8)
- The backend running on `http://localhost:8080` (see the [main README](../README.md#-getting-started))

```bash
cp .env.example .env        # add your Razorpay key id and Google Maps key
npm install
npm run dev                 # http://localhost:5173
```

The backend allows `http://localhost:5173` and `http://127.0.0.1:5173` by default. If you serve the
app anywhere else, add that origin to the backend's `CORS_ALLOWED_ORIGINS`.

### Scripts

| Command | What it does |
|---|---|
| `npm run dev` | Start the dev server with hot reload |
| `npm run build` | Production build into `dist/` |
| `npm run preview` | Serve the production build locally |
| `npm run lint` | Lint with Oxlint |
| `npm test` | Run the tests once. No backend needed, but Node.js 22.12+ is |
| `npm run test:watch` | Re-run tests as files change |

### Environment variables

| Variable | Purpose |
|---|---|
| `VITE_API_BASE_URL` | Backend URL, without a trailing slash. Defaults to `http://localhost:8080` |
| `VITE_RAZORPAY_KEY_ID` | Razorpay key id. A fallback: the backend also returns it with each payment |
| `VITE_GOOGLE_MAPS_API_KEY` | Address search and the map pin when saving a delivery address |

---

## Pages and who can open them

| Path | Page | Who |
|---|---|---|
| `/` | Home: storefront with search, category filters and pages of products | Everyone |
| `/products/:id` | Product detail | Everyone |
| `/cart` | Cart | Everyone |
| `/login` · `/login/customer` · `/login/manager` · `/login/admin` | Sign in by role | Everyone |
| `/register` · `/verify-email` | Sign up and confirm the emailed code | Everyone |
| `/checkout` | Address, contact and Razorpay payment | Customer |
| `/customer/orders` · `/customer/orders/:id` | Order history and invoice | Customer, admin |
| `/account` | Profile, saved addresses, password, account deletion | Any signed-in user |
| `/inventory/dashboard` | Operations dashboard | Inventory manager |
| `/inventory/orders` · `/admin/orders` | Orders: search, status tabs, fulfilment | Inventory manager, admin |
| `/inventory/manage` | Stock levels and stock operations | Inventory manager, admin |
| `/inventory/batches` | Batches by expiry date, write-off | Inventory manager, admin |
| `/inventory/history` | Stock movement history | Inventory manager, admin |
| `/inventory/suppliers` | Suppliers | Inventory manager, admin |
| `/reports` | Sales and waste; managers see waste only | Inventory manager, admin |
| `/admin` | Admin overview | Admin |
| `/admin/products` · `/admin/categories` · `/admin/users` | Catalogue and staff management | Admin |

Only inventory managers can move an order through its statuses; the admin sees the status and can
cancel. The server enforces every role rule; the frontend only hides what a role can't use.

The inventory and admin pages are downloaded the first time someone opens one, so customers never load
them.

---

## How it talks to the backend

**One Axios instance** ([`src/api/axiosInstance.js`](src/api/axiosInstance.js)) handles every request:
- adds the access token as `Authorization: Bearer …`
- sends the httpOnly refresh-token cookie (`withCredentials`), which page scripts can't read
- renews the access token shortly before it expires, and on a `401` renews once and retries the request
- shares one renewal between parallel requests, since each refresh token works only once
- signs the user out only when renewal fails, and turns API errors into readable messages

**Services** ([`src/services`](src/services)) wrap the endpoints, one file per area (orders, products,
inventory, suppliers and so on). Pages call services, never Axios directly.

**Paged lists.** The backend returns `{ content, page }` for every list.
[`src/utils/paging.js`](src/utils/paging.js) builds the query (`page`, `size`, `sort`, filters; arrays
become repeated parameters such as `status=PLACED&status=PENDING_PAYMENT`) and reads the response.
Search boxes and filters run on the server, with a short pause after typing, and
[`Pagination`](src/components/common/Pagination.jsx) shows Previous / Page X of Y / Next when there is
more than one page.

**State**
- [`AuthContext`](src/context/AuthContext.jsx): the signed-in user and role. The access token is kept
  in `localStorage` (`bakery_token`, `bakery_user`); a reload with an expired token renews it.
- [`CartContext`](src/context/CartContext.jsx): the cart in `localStorage` (`bakery_cart`). It
  re-checks price and stock for just its own products (`/api/products?ids=…`) and adjusts quantities
  to what is available.

**Payments.** Checkout creates the order (which holds the stock for 15 minutes), loads Razorpay
Checkout on demand, then asks the backend to verify the payment signature.

**Images.** Product photos are served by the backend from `/images/products/…`.

---

## Project structure

```text
src/
├── api/           Axios instance: auth header, session renewal, error messages
├── assets/        logo
├── components/
│   ├── address/   address form and Google Maps location picker
│   ├── auth/      role sign-in form, password reset
│   ├── charts/    revenue chart and its styles
│   ├── common/    navbar, footer, pagination, protected route, select, error boundary
│   ├── orders/    order table, details, confirmations, status and payment badges
│   ├── products/  product cards; product form, pictures and status dialogs
│   ├── staff/     manager table; register, deactivate and delete dialogs
│   └── suppliers/ supplier table, form and status dialog
├── context/       auth and cart state
├── hooks/         useProductCatalog: the storefront's server-side search and paging
│                  useDelayedSearch: search text sent after a pause in typing
├── pages/
│   ├── public/    home, product detail, sign in, sign up, email verification
│   ├── customer/  cart, checkout, orders, account
│   ├── inventory/ dashboard, stock, batches, stock history, suppliers
│   ├── reports/   sales and waste
│   └── admin/     overview, orders, products, categories, users
├── services/      one module per API area
├── styles/        the stylesheet, one file per area
├── test/          test setup and helpers
├── utils/         API errors, roles, paging, formatting and address helpers
├── App.jsx        routes and role guards
└── index.css      loads the files in styles/; their order matters, as later ones can override earlier ones
```

Tests sit next to the file they cover, as `*.test.js` or `*.test.jsx`.
