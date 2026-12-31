# Progress

One short entry per step. Newest at the bottom.

## Step 1 - Data model and feature list review

- **Done:** `docs/DATA_MODEL.md` (PostgreSQL tables and sample data) and `docs/FEATURES.md` (15 included
  features, future work, assumptions) were reviewed as the base for the API.
- **Decisions:** Orders copy the address, title and price. Books are hidden, not deleted. Tax is 12
  percent by default and can be changed. Delivery is free.
- **Problems:** The cart screen shows 470 rupees and the payment screen 580. The server calculates one total.
- **Test result:** Not applicable (documents only).
- **Next step:** Step 2, API specification.

## Step 2 - API specification

- **Done:** Wrote `docs/openapi.yaml` with 29 endpoints under `/api` (auth, catalogue, books,
  recommendations, admin books, cart, addresses, checkout quote, orders, payments, cancel, buy again).
  Added the decisions to the Assumptions section of `docs/FEATURES.md`.
- **Decisions:**
  - A customer sees only their own data; another user's record gives 404.
  - Stock, gift points and `copiesSold` change on successful payment and are reversed on cancel.
  - Only a confirmed order can be cancelled, within 48 hours.
  - Recommendations skip books already bought; bestsellers are the fallback.
  - Token lasts 1 hour; password is 8 to 72 characters.
  - Hidden books cannot be restored. Each filter takes one value. No coupon admin endpoints.
  - Full list: `docs/FEATURES.md`, Assumptions.
- **Problems:** The wireframe images could not be viewed, so only the PDF text was used. Two YAML
  parse errors (a colon inside plain text) were fixed by quoting.
- **Test result:** Redocly lint: valid, 12 style warnings (no license, no tag descriptions, no 4xx on
  `/categories` and `/brands`).
- **Next step:** Step 3, Spring Boot foundation.

## Step 3 - Spring Boot foundation

- **Done:** Maven project in the root with the Maven Wrapper (Maven 3.9.11), Java 21, Spring Boot 4.1.4,
  springdoc 3.1.1. Packages `controller`, `service`, `repository`, `entity`, `dto`, `config`, `exception`.
  All 11 tables as entities. Flyway `V1__create_schema.sql` (schema, checks, indexes, partial unique
  payment index) and `V2__sample_data.sql` (9 books, 23 categories, 3 brands, coupon BOOK100; uses
  `ON CONFLICT DO NOTHING`). `AdminSeeder` creates one admin from `.env` only if it does not exist.
  One JSON error format (`ErrorResponse`, `GlobalExceptionHandler`), also used for 401 and 403.
  `.env.example` with placeholders. Tests use `bookstore_test` (profile `test`).
- **Decisions:** Hibernate only validates (`ddl-auto=validate`). No API endpoint was created, because none is
  finished yet. Everything except the API docs needs sign-in until the auth step. `JWT_SECRET` is read into
  `app.jwt.secret` but not used yet. Only `UserRepository` exists; others come with their endpoints.
  Default generated Spring user is switched off.
- **Problems:** The machine's default `java` is 17, so JDK 21 must be on `JAVA_HOME` for Maven. The real
  PostgreSQL password is unknown, so tests were run on a throwaway PostgreSQL cluster (port 5433,
  database `bookstore_test`, set with `SPRING_DATASOURCE_URL`), removed afterwards. `bookstore` and
  `bookstore_test` must be created on the local PostgreSQL before the first run.
- **Test result:** 9 tests, 0 failures (4 database/sample data/seed, 5 error format).
- **Next step:** Step 4, authentication (register, login, logout).

## Change - Application port

- **Done:** Port 8080 was already used on the developer's laptop, so `server.port` is now 8081 in
  `application.properties`. No other file mentioned the port (`docs/openapi.yaml` uses the relative
  server `/api`; `AGENTS.md`, README and `.env.example` have no port). The tests were not run again,
  because they use no port.

## Step 4 - Auth, categories, brands and books endpoints

- **Done:** 13 endpoints from `docs/openapi.yaml`: `POST /auth/register`, `/auth/login`, `/auth/logout`;
  `GET /categories`, `/brands`; `GET /books` (search, filters, sort, paging), `/books/bestsellers`,
  `/books/new-launches`, `/books/{id}`, `/books/{id}/related`; admin `POST /books`, `PUT` and `DELETE /books/{id}`.
  `/recommendations` is left for a later step. New: `AuthController`, `CatalogueController`, `BookController`;
  `AuthService`, `JwtService`, `CatalogueService`, `BookService`; `JwtConfig`, `OpenApiConfig`; repositories for
  books, brands, categories and revoked tokens; DTO records. `SecurityConfig` now reads the bearer token and
  gives guests the read endpoints; book create, change and remove need `ADMIN`.
- **Decisions:**
  - Passwords are hashed with BCrypt. Request records hide the password in `toString`. No response, token or
    log line has a password or a hash (checked by tests that capture the output).
  - JWT is signed HS256 with `JWT_SECRET` (at least 32 characters), lasts 3600 seconds, no extra time after
    expiry. It has a unique `jti` and a `role` claim. Logout stores only the `jti` and expiry in
    `revoked_tokens`; the decoder rejects a revoked token. Expired records are removed on each logout.
  - Registration always creates a `CUSTOMER` with 100 gift points. A body with a `role` or any other extra
    field gives 400 (`spring.jackson.deserialization.fail-on-unknown-properties=true`), as the contract says
    `additionalProperties: false`. Email is trimmed and stored in lower case; a duplicate gives 409.
  - Related books: active books sharing at least one category, not the book itself, each once, sorted by
    `copiesSold` then id. Bestsellers by `copiesSold`, new launches by `launchDate`, ties by id.
  - Delete only sets `active = false`. The row stays, so old `order_items` still point to it (checked with a
    test). A hidden book gives 404 for get, update, delete and related, and is left out of every list.
  - A missing `brandId` or category id gives 400 `VALIDATION_FAILED`; duplicate `categoryIds` also 400.
  - Swagger UI has an **Authorize** button (scheme `bearerAuth`, HTTP bearer, JWT). Paste the token from
    `/api/auth/login` without the word "Bearer". Guest endpoints are marked with an empty security list.
    The token is kept after a page reload (`springdoc.swagger-ui.persist-authorization=true`).
  - Dependency added: `spring-boot-starter-security-oauth2-resource-server` (Nimbus JWT and bearer filter).
- **Problems:**
  - The existing `GlobalExceptionHandler` named the field `input` for a body error when the method also
    has a path-variable check. Fixed: body errors now give the real field name (for example `price`).
  - `ErrorFormatTest` used `GET /api/books` as its "needs sign-in" example. Books are public now, so it uses
    `GET /api/cart` (not built yet, still needs a token). The assertions are the same.
  - A test that checked per-endpoint security in `/v3/api-docs` was wrong about the output: the bearer
    requirement is at the top level and only guest endpoints carry `security: []`. The test was corrected.
- **Test result:** 102 tests, 0 failures (`./mvnw test`, database `bookstore_test`): auth 27, books read 46,
  books admin 15, categories and brands 2, Swagger bearer 3, existing foundation 9. They cover success,
  invalid input, 401 (none, garbage, expired, wrong key, logged out), 403 (customer on admin endpoints), 404,
  every filter and sort, paging, duplicate email (409, also other letter case and the admin email) and
  duplicate ISBN. Each API test runs in a transaction that is rolled back, so the sample data is unchanged.
- **Next step:** Step 5, cart and addresses (or `/recommendations`, which was left out of this step).

## Step 5 - Cart, addresses, checkout quote and orders (create, list, read)

- **Done:** 12 endpoints from `docs/openapi.yaml`: `GET /cart`, `POST /cart/items`, `PUT` and `DELETE /cart/items/{id}`;
  `GET` and `POST /addresses`, `PUT` and `DELETE /addresses/{id}`; `POST /checkout/quote`; `POST /orders`,
  `GET /orders`, `GET /orders/{id}`. New: `CartController`, `AddressController`, `CheckoutController`,
  `OrderController`; `CartService`, `AddressService`, `CheckoutService`, `OrderService`; repositories for cart items,
  addresses, coupons and orders; DTO records. Setting `app.tax-rate=0.12` added to `application.properties`.
  Payments, cancel, buy-again and `/recommendations` are not built (next step).
- **Decisions:**
  - One calculation: `CheckoutService.calculate` is used by both the quote and order creation, so they cannot
    differ. Nothing is read from the client except `couponCode`, `pointsToUse` and `addressId`. A body that has
    `total`, `subtotal`, `discount` and so on gives 400 (extra fields are not allowed, as in step 4).
  - Calculation: subtotal = current price x quantity; tax = subtotal x rate, rounded half up to 2 decimals;
    delivery 0.00; discount = coupon amount, not more than subtotal + tax; points used = `pointsToUse`, not more
    than the whole rupees left after the discount; total = what is left, never below 0.
  - Order creation copies the address (phone = code + number), each title and unit price; status
    `PENDING_PAYMENT`. It does not change stock, gift points or the cart (that is for the payment step).
  - Errors: empty cart 409 `CART_EMPTY`; unknown, inactive or expired coupon 400 `INVALID_COUPON`; more points
    than the balance 400 `INSUFFICIENT_GIFT_POINTS`; hidden book in the cart 409 `BOOK_UNAVAILABLE`; cart quantity
    above stock 409 `INSUFFICIENT_STOCK` (also when adding to the cart). Coupon code is not case sensitive and is
    returned in upper case.
  - Another customer's cart line, address or order gives 404 (`CART_ITEM_NOT_FOUND`, `ADDRESS_NOT_FOUND`,
    `ORDER_NOT_FOUND`). Admins also get 404 for another user's order. Every query is filtered by the user id from
    the token.
  - Adding a book already in the cart adds to that line (201 for a new line, 200 for an existing one). The cart shows
    the current price. Orders are listed newest first.
- **Problems:** None. The wireframe-style example (Joy of Minimalism + The Path to Success + BOOK100) gives
  508.00 / 60.96 / 100.00 / 468.96, as required.
- **Test result:** 132 tests, 0 failures (`./mvnw test`, database `bookstore_test`): 102 from before plus 30 new
  (cart and addresses 10, checkout and orders 20). They cover the worked example, each rule (empty cart, expired,
  unknown and inactive coupon, too many points, stock and hidden book), amounts from the client rejected, quote
  equals order, discount and points caps, the order keeping its address, title and price after they change, and one
  customer using another's cart, address or order. Each test runs in a rolled-back transaction.
- **Next step:** Step 6, payments, cancel, buy-again and `/recommendations`.

## Step 6 - Payments, cancel, buy-again and recommendations

- **Done:** 4 endpoints from `docs/openapi.yaml`: `POST /orders/{id}/payments`, `POST /orders/{id}/cancel`,
  `POST /orders/{id}/buy-again`, `GET /recommendations`. New: `PaymentService` (pay and cancel), `BuyAgainService`,
  `RecommendationService`, `RecommendationController`, `ClockConfig` (injectable `Clock`), `PaymentRepository`, DTO
  records; new queries in the order, book, user and cart repositories. `OrderController` has the three order endpoints.
- **Decisions:**
  - Payment is one transaction. Order of work: lock the order row (`select ... for update`), check it is
    `PENDING_PAYMENT`, reduce stock and add `copiesSold` (books in id order), use the gift points, empty the cart,
    confirm the order, save the `SUCCESS` payment. Any failure rolls everything back, also the payment record.
  - Stock and gift points use conditional updates (`... where stock >= :q`, `... where gift_points >= :p`), so they
    never go below zero. The second of two concurrent payments waits for the row lock, then sees the new value.
  - Errors (all 409): order not pending `ORDER_NOT_PAYABLE` (also for a confirmed or cancelled order);
    `INSUFFICIENT_STOCK`; `BOOK_UNAVAILABLE` (book hidden after the order was made); `INSUFFICIENT_GIFT_POINTS`.
  - `tok_decline` saves a `DECLINED` payment, answers 201 and leaves the order `PENDING_PAYMENT` and everything
    else unchanged; the customer can pay again. The amount is always the order total.
  - The estimated delivery date is calculated again when the payment succeeds (today + the longest delivery days),
    so the confirmation shows a date counted from the payment. The whole cart is emptied, as the task says.
  - Cancel: only `CONFIRMED`, and only until `confirmedAt` + 48 hours (exactly 48 hours is still allowed; one second
    later gives 409 `CANCEL_WINDOW_EXPIRED`). A second cancel or a pending order gives 409 `ORDER_NOT_CANCELLABLE`.
    It gives back stock and gift points, reduces `copiesSold`, marks the payment `REFUNDED` with `refundedAt`, sets
    the order `CANCELLED`. A hidden book gets its stock back too. Locking is the same as for payment.
  - "Now" comes from an injected `Clock` (`Clock.systemDefaultZone()`); tests replace it with a `MutableClock`.
  - Buy again works for an order in any status. A hidden book is skipped (`BOOK_UNAVAILABLE`); a book where cart
    quantity + ordered quantity is more than the stock is skipped (`INSUFFICIENT_STOCK`); added quantities are added
    to an existing cart line. If nothing can be added: 409 `NOTHING_ADDED`, cart unchanged.
  - Recommendations: active books in the categories of the caller's `CONFIRMED` orders, without any book in those
    orders, by `copiesSold` then id, paged. If there is no history, or nothing is left, the bestsellers the caller
    has not bought. Pending, declined and cancelled orders do not count as history.
- **Problems:** The test transaction is shared by all requests of one test, so a bulk update left a stale `Book` in the
  persistence context. The test helpers write and clear it after every request. Rules that need a real rollback
  (several books, points failing after stock) cannot be checked in a rolled-back test, so they are in the new
  `PaymentConcurrencyTest`.
- **Test result:** 172 tests, 0 failures (`./mvnw test`, database `bookstore_test`, run twice): 132 from before plus 40
  new (payment 11, cancel 8, buy-again and recommendations 16, real transactions 5). Rules covered: success
  changes everything once; decline changes nothing; second payment 409; stock short 409 and nothing changed;
  hidden book 409; strict request body; cancel inside the window, 1 second before, exactly 48 hours, 1 second after;
  cancel twice; stock, points, `copiesSold` and refund after cancel; buy again (hidden, low stock, existing line,
  nothing added, any order status); recommendations (history, several categories, nothing left, no history, hidden,
  only confirmed orders, paging). `PaymentConcurrencyTest` runs without a test transaction: two payments for the
  last copy (one 201, one 409, stock 0), the same order paid twice at once, two orders using the same 100 points at
  once, a later book short rolls back the earlier book, and points short rolls back the stock. It deletes its own
  users and books after each test; the second full run passed with the same counts, so nothing was left behind.
- **Next step:** Step 7, the React user interface in `frontend/`.


## Step 7, part 1 - User interface: register, sign in, catalogue and book page

- **Done:** React 19 + TypeScript + Vite 8 app in `frontend/` (dependencies: `react`, `react-dom`, `react-router-dom`;
  dev: `vite`, `@vitejs/plugin-react`, `typescript`, type packages). Dark theme with blue buttons, laid out from the
  two wireframes. Pages: catalogue (`/`), book (`/books/:id`), sign in (`/login`), register (`/register`). The backend
  was not changed. `.gitignore` already had `node_modules/` and `frontend/dist/`. `AGENTS.md` has the frontend commands.
  - All API calls are in one typed client, `src/api/client.ts` (types in `src/api/types.ts`). It uses only these
    endpoints from `docs/openapi.yaml`: `/auth/register`, `/auth/login`, `/auth/logout`, `/categories`, `/brands`,
    `/books`, `/books/bestsellers`, `/books/new-launches`, `/books/{id}`, `/books/{id}/related`, `/recommendations`,
    `POST /cart/items`. In development `/api` goes to `http://localhost:8081` through the Vite proxy
    (`vite.config.ts`).
  - The token and the user are kept in `sessionStorage` only (`src/auth/session.ts`). A 401 for a stored token clears it.
  - Catalogue: category menu on the left; search, language, format, brand, price range and sort; rows Recommended for
    You (signed in), Bestsellers and New Launches. A category, search or any filter or sort replaces the rows with the
    matching books (12 per page, Previous / Next). The filters are kept in the address (`?categoryId=...`), so the back
    button and links work. Category, publisher and language links on a book open the catalogue with that filter.
  - Book page: cover, title, author, description, publisher, format, categories, price, delivery date, Add to Cart,
    language, copies sold, Related Reads on the right (3 books). A guest who presses Add to Cart goes to sign in and
    comes back to the book afterwards. A signed-in user adds 1 copy; errors such as `INSUFFICIENT_STOCK` are shown.
  - Prices as `₹399.00`, dates as `Mon, 21 Jul`. The cover is a plain colour with the title. Loading, empty and error
    messages (with "Try again") for every list and page. Every input has a label; the user menu closes with Escape;
    the layout works down to 390 px wide (the category menu becomes a scrolling row).
- **Decisions:**
  - Header has only "Book Worm" and the user menu (Sign in / Register for a guest). My Orders and the cart icon with the
    count are left for part 2, because they would have nothing to open yet. Wishlist, reviews, ratings and writer
    pages are left out.
  - A guest sees Bestsellers in place of Recommended for You, so the page has two rows (Bestsellers, New Launches)
    instead of showing the same books twice. The row is called "Bestsellers", not "this Month", because the API
    counts all copies sold.
  - After registering, the app signs the user in with the same details (register then login), because the API
    returns no token on register.
  - The API has no language list, so the Language options are the languages of the first 100 books. Price ranges are
    fixed (under 200, 200 to 399.99, 400 to 599.99, 600 and above). "Relevance" in the wireframe is "Newest"
    (`launch_date_desc`, the API default); the other sorts are the ones the API has.
  - A book with `stock` 0 shows a disabled "Out of stock" button.
- **Problems:** The wireframe images were first not visible to Bob (outside the workspace); they were attached to
  the chat afterwards. The headless browser used for screenshots has a minimum width of about 500 px, so the 390 px
  check was done in a 390 px iframe.
- **Test result:** No automated frontend tests were asked for. `npm run build` (type check and production build):
  passes, 36 modules, no errors or warnings. Checked by hand against the running backend (sample data) through the
  Vite proxy: bestsellers, new launches, related books, search with price range and sort, register, login,
  recommendations, add to cart, logout (token then gives 401). Headless Edge screenshots of the catalogue and book
  page (1584 px) and of a filtered catalogue (390 px) were compared with the wireframes. Test user `uitest...@example.com`
  was left in the local `bookstore` database with one cart line. Backend tests were not run (no backend change).
- **Next step:** Step 7, part 2: cart icon with count, My Orders, cart, checkout and payment screens.

## Step 7, part 2 - User interface: cart, checkout, payment, confirmation, and orders

- **Done:** Completed user interface for cart, checkout, payment simulation, purchase confirmation, and order history in `frontend/`.
  - Added `CartContext` and updated `Header`: Cart icon with item count badge updating on add, update, remove, and checkout completion; "My Orders" link in header.
  - Cart and checkout (`/cart`, `/checkout`): Displays cart lines with quantity adjustment and removal; saved address selection and new address creation (`GET`/`POST /addresses`); server-driven quote (`POST /checkout/quote`) showing subtotal, tax, free delivery, coupon discount, gift points redemption, and grand total. Totals are never calculated client-side.
  - Simulated payment dialog (`PaymentModal`): Allows selecting payment method (Credit Card, Debit card, UPI, Wallet) and test outcome (`tok_success` / `tok_decline`) without collecting real card numbers or CVVs. Disables pay button during processing and allows retry on decline with server message display.
  - Confirmation screen (`ConfirmationModal`): Displays purchased items, total paid, and estimated delivery date with link to continue shopping.
  - My Orders (`/orders`): Displays user's order history, Buy Again action (adds available books to cart and reports skipped items), order cancellation within 48h window for confirmed orders, and "Continue to Pay" for pending payment orders.
  - Added Vitest + Testing Library component test suite for Register, Login, Cart Totals (server quotes and coupon discount), and Payment decline flow.
  - Updated `AGENTS.md` with the `npm test` frontend command.
- **Decisions:**
  - Amounts and totals are strictly derived from `/checkout/quote` and `/orders` responses and never computed in the browser.
  - Payment is explicitly noted as simulated and uses only test tokens `tok_success` / `tok_decline` per OpenAPI contract.
- **Problems:** None.
- **Test result:** `npm test` passed (4 test files, 8 tests, 0 failures). `npm run build` (TypeScript check and Vite production build) passed with 0 errors or warnings.
- **Next step:** Full project verification or deployment.

## Step 7, part 2 - Bug fix: duplicate unpaid orders and token expiration

- **Problem:** Clicking Pay Now, closing the payment dialog without paying, and clicking Pay Now again created duplicate `PENDING_PAYMENT` orders for the exact same cart.
- **Done:**
  - Implemented pending order snapshot tracking in `sessionStorage` (`src/cart/pendingOrder.ts`): tracks order ID, user, address, coupon, points, and cart items signature.
  - If Pay Now is clicked again with unchanged items/address/coupon/points, the frontend queries `GET /orders/{id}` to verify the order is still `PENDING_PAYMENT` on the server and reopens the payment window for that order instead of calling `POST /orders`.
  - If anything changed in the cart, address, coupon, or points, a new order is created.
  - Added double-click protection on Pay Now to prevent concurrent duplicate order creation.
  - Added notification on Cart page when closing the payment window: "Your order is saved in My Orders and you can pay later."
  - Saved pending order snapshot is cleared upon successful payment and on user sign-out (`SIGNED_OUT_EVENT`).
  - Added tests in `src/test/PendingOrderAndAuth.test.tsx` covering pending order reuse, changed cart behavior, double-click protection, and 401 token expiration session clearing and re-sign-in prompt.
- **Test result:** `npm test` passed (5 test files, 12 tests, 0 failures). `npm run build` passed with 0 errors or warnings.
- **Next step:** Full project verification or deployment.

## Step 8 - Test cases, coverage and API check

- **Done:**
  - Compared the 40 cases in `docs/TEST_CASES.md` with the tests. Added the column **Automated test** (class#method)
    to that file. 29 cases were already covered; 11 had no complete test and got a new one in `TestCaseGapsTest`
    (TC-07, 08, 10, 14, 15, 17, 18, 20, 21, 25, 31 - names start with the case id); 5 existing tests got missing checks
    (TC-13 no book created, TC-27 cart unchanged, TC-34 points unchanged, TC-35 `cancelledAt`, TC-37 copies sold,
    points, cart and no refund).
  - Added JaCoCo 0.8.13 to `pom.xml`. `./mvnw test` now writes `target/site/jacoco/index.html` (and `jacoco.csv`).
  - Started the app (separate temporary schema in the local database, dropped afterwards) and sent 254 requests, one for
    every documented status of every endpoint plus invalid input. Each answer was checked against `docs/openapi.yaml`:
    status, documented or not, body schema (required fields, types, enums, patterns, formats, `multipleOf`, extra
    fields), money with exactly two decimals, `Location` header, sort order, `Content-Type`. The OpenAPI document that
    springdoc generates (`/v3/api-docs`) was compared with the spec file too.
  - Added a section "Review against openapi.yaml" at the end of `docs/TEST_CASES.md`.
- **Bugs found and fixed (in the code, not in the tests):**
  1. A number type was not exact: `"quantity":"1"`, `1.5`, `"bookId":"2"`, `"pointsToUse":1.5`, `"price":"10.00"` and
     `"method":1` were accepted, because Jackson converts them. The spec says integer, number and enum, so they must
     give 400. Fixed with three lines in `application.properties` (`accept-float-as-int=false`,
     `allow-coercion-of-scalars=false`, `datatype.enum.fail-on-numbers-for-enums=true`). Tests: `RequestTypesTest`
     (11 tests; 10 of them fail with the old settings).
  2. The message for a cart `quantity` below 1 was `must be greater than or equal to 1`; TC-18 and the spec example
     say `must be 1 or more`. Fixed in `CartItemCreate` and `CartItemUpdate`. Test: TC-18.
- **Differences left open (the running API against `docs/openapi.yaml`):**
  1. `estimatedDeliveryDate` of an order: the spec says it is fixed when the order is created; the API calculates it
     again when the payment succeeds (Step 6 decision). Not changed; decide which one is right.
  2. An unknown field or malformed JSON gives code `BAD_REQUEST` with no `details`; the spec example for 400 is
     `VALIDATION_FAILED` with `details`. Only the example differs; the status is 400 as documented.
  3. Answers the spec does not list: 405 `METHOD_NOT_ALLOWED`, 415 `UNSUPPORTED_MEDIA_TYPE`, 406 `NOT_ACCEPTABLE`, 404
     `NOT_FOUND` for an unknown path (a guest gets 401 there). They use the `Error` format.
  4. The generated `/v3/api-docs` is poorer than the file: server and paths (`http://localhost:8081` and `/api/...`
     instead of server `/api`), no 400/401/403/404/409 responses and no `Error` schema, `POST /books` and `POST /orders`
     shown as 200 (really 201), `POST /cart/items` only 200 (also 201), response type `*/*`, schemas named `...Response`,
     tags are the controller names, no `required` lists, no `additionalProperties: false`, no `nullable` (for example
     `couponCode`), `sort` without values, no `multipleOf`, no `uniqueItems`, `minLength` 0 instead of 1 on texts,
     payment `token` as a pattern instead of an enum. The behaviour is right (checked by the requests); only the
     generated document is not the contract. `docs/openapi.yaml` stays the contract.
- **Test cases that do not match the spec:** none. Points where the case leaves room are listed in `docs/TEST_CASES.md`.
- **Test result:** backend `./mvnw test`: 194 tests, 0 failures (was 172). Frontend `npm test`: 12 tests, 0 failures
  (unchanged, no frontend change; the app sends real numbers, so the stricter types do not affect it).
  Backend line coverage (JaCoCo): **95.28 %** (807 of 847 lines). By package: controller 100 %, service 98.7 %, dto 95.8 %,
  entity 93.0 %, config 86.7 %, exception 84.2 %. Least covered: `AdminSeeder` (9 lines missed), `GlobalExceptionHandler`
  (6 missed).
- **Next step:** Decide difference 1 (delivery date), then full project verification or deployment.

## Step 8, follow-up - Decisions on the open differences, and Swagger shows our own spec

- **Done (`docs/openapi.yaml` only, behaviour unchanged):**
  1. Delivery date: the description now says an order's `estimatedDeliveryDate` is calculated when the order is
     created and again when the payment succeeds (a decline or a cancel does not change it). The same sentence is on
     the `Order.estimatedDeliveryDate` field.
  2. Unknown fields: the `BadRequest` response has two examples, `VALIDATION_FAILED` with `details` and `BAD_REQUEST`
     (`Failed to read request`) without `details`, and its description says when each is used.
  3. 405 `METHOD_NOT_ALLOWED`, 406 `NOT_ACCEPTABLE` and 415 `UNSUPPORTED_MEDIA_TYPE` are explained once in the
     "Errors" part of the API description, not on each endpoint.
- **Done (Swagger):**
  - Only one copy of the contract: `docs/openapi.yaml`. `pom.xml` (maven-resources-plugin, phase `process-resources`)
    copies it to `target/classes/static/openapi.yaml`, so the running app serves it at `/openapi.yaml`.
  - `application.properties`: `springdoc.swagger-ui.url=/openapi.yaml`. `SecurityConfig` lets `/openapi.yaml` through
    without sign-in. Swagger UI (`/swagger-ui.html`) now shows our spec: our title, tags, the `/api` server
    (resolved to `http://localhost:8081/api`, so "Try it out" calls the same host) and the Authorize button
    (`bearerAuth`: paste the token from `POST /auth/login`; the token stays after a reload).
  - Checked on the running app, including a headless Edge render of the Swagger page: title, server `/api`,
    Authorize button, 9 tag sections.
- **Decisions:**
  - The code-generated document (`/v3/api-docs`, `OpenApiConfig`, `SwaggerBearerTest`) stays as it was. springdoc
    disabled it together with `/v3/api-docs/swagger-config`, which Swagger UI needs, so it cannot be switched off
    alone. Nobody reads it any more; the Swagger page shows our file.
  - Existing tests changed: none. New: `SwaggerSpecTest` (2 tests): `/openapi.yaml` is served without sign-in and is
    the same text as `docs/openapi.yaml`; the Swagger page opens without sign-in and its config points to
    `/openapi.yaml`.
- **Test result:** Redocly lint of `docs/openapi.yaml`: valid, 12 warnings (same as Step 2: style only). Backend
  `./mvnw test`: 196 tests, 0 failures (was 194). Line coverage 95.28 %. Frontend not touched.
- **Next step:** Full project verification or deployment.

## Code review fixes - 13 findings fixed, 8 dismissed

A code review of the branch gave 21 findings. Each of the 13 below was first checked in the code. All 13 were real
(point 9 only partly as the reviewer described it, see the note). No Flyway file was changed (V1 and V2 are as they were).

### Fixed (13)

| # | Finding | What was done |
|---|---------|---------------|
| 1 | Wrong coupon or too many gift points hide the checkout | `CartPage`: when the quote fails the coupon box, Remove (coupon), the points box, a new Remove Points button and Pay Now stay visible. The server's message is shown. Pay Now is switched off until there is a valid total. The customer can correct or remove the value. |
| 2 | An old quote answer can replace a newer one | `CartPage`: every quote request gets a number; an answer or an error of an older request is ignored. The counter also goes up when the page is left. |
| 3 | A failed quantity change or remove shows nothing | `CartPage`: the server's message is shown under that book (`role="alert"`) and is cleared on the next try. The buttons of that book are disabled while its request runs; other books are not affected. |
| 4 | Failed address load shows an empty address form | `CartPage`: an error with "Try again" replaces the address form and list. Pay Now is off. A customer with really no address still sees the form. |
| 5 | Gift points in the user menu wrong after payment, cancel, refresh | Only existing APIs. `AuthContext.setGiftPoints`; the balance is lowered by `order.pointsUsed` after payment, raised after cancel, and set from `giftPointsAvailable` of every quote. The user is kept in `sessionStorage`, so a reload shows the same value. `CartContext`, `CartPage` and `OrdersPage` now depend on `userId`, so a new balance does not reload the cart or the orders. |
| 6 | `useFetch` uses the answer of an aborted request | `useFetch`: the success handler checks `signal.aborted` first. |
| 7 | Double-click test | `PendingOrderAndAuth.test.tsx`: the order is resolved once with `await act(...)`, outside `waitFor`; the test ends by checking that `createOrder` was called exactly once. |
| 8 | Payment empties the whole cart | `PaymentService.removePaidBooksFromCart`: for every book of the order the ordered quantity is taken off the cart line; the line is deleted if nothing is left (also when the cart has fewer copies than the order, or the line is already gone). Other books stay. `deleteAllByUser` was removed. `docs/openapi.yaml` (3 places) and `docs/FEATURES.md` say this now. The Step 6 sentence "the whole cart is emptied" is replaced by this. `docs/TEST_CASES.md` TC-29 and TC-31 wording updated. |
| 9 | `toLowerCase`/`toUpperCase` without a locale | `Locale.ROOT` in `AuthService` (register and login), `AdminSeeder`, `User.setEmail`, `Coupon.setCode` and `DatabaseSetupTest`. `BookService` already used it. |
| 10 | Login time shows if an email exists | `AuthService`: a dummy bcrypt hash made at start-up; for an unknown email the password is still checked against it, then the same 401 as for a wrong password is thrown. |
| 11 | Same ISBN or same cart line at the same time gives 500 | `BookService.create`: `saveAndFlush`, and a `DataIntegrityViolationException` becomes 409 `ISBN_ALREADY_EXISTS` (same method as `register`). `CartService.add`: the user row is locked first (`UserRepository.findForUpdate`, `PESSIMISTIC_WRITE`), so two adds by the same user run one after the other: one 201, one 200, one line, summed quantity. |
| 12 | Database URL fixed in the properties | `spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/bookstore}`. `DB_URL` added to `.env.example`. Tests are not affected (`application-test.properties` sets its own URL). |
| 13 | `Address` schema: `allOf` with `additionalProperties: false` rejects `id` | `Address` in `docs/openapi.yaml` is now one flat object that lists all its fields (a comment says why). Checked every schema: the other two `allOf` uses (`CartItem.lineTotal` and `PaymentResult.order`) only point to a schema that is open or has no closed parts of its own, so they are fine. Every other `additionalProperties: false` schema is a stand-alone request schema. |

- **Note on point 9:** the reviewer said the database check and Java could disagree on a Turkish dotless "i". The
  database `lower()` does not do that, but the Java methods without a locale use the default locale of the server, so the
  same email could be saved differently on two servers. The fix is right for that reason.

### Dismissed (8) - the code is not changed

Frontend (3):
- `CataloguePage` builds the language filter from the first 100 books only.
- `formatDeliveryDate` does not check its input.
- `vite.config.ts` has a fixed proxy target.

Backend (3):
- `V2__sample_data.sql` puts sample data and the `BOOK100` coupon in a migration (this is how the sample data is
  loaded; V1 and V2 must stay as they are).
- `AuthService` has the 100 starting gift points in the code in 3 places.
- `application-test.properties` has the test database URL fixed (tests must only use `bookstore_test`).

Test code (2):
- `MutableClock.withZone` ignores the zone.
- `PaymentConcurrencyTest.newBook` makes a random ISBN that could collide.

### Tests added or changed

- Frontend, new `CartFixes.test.tsx` (11 tests): points 1 (coupon and gift points), 2 (slow answer and slow error),
  3 (quantity and remove), 4 (error with Retry, and the form for a customer with no address), 5 (payment, cancel,
  quote, each with a reload). Point 7: `PendingOrderAndAuth.test.tsx` changed.
- Backend, point 8: `PaymentTest` - the old test `theWholeCartIsEmptiedEvenForBooksNotInTheOrder` was replaced by 5
  tests (other book stays, only the ordered quantity is taken off, the line goes when the cart has fewer copies, the
  paid book is no longer in the cart, a declined payment leaves the cart).
- Backend, point 11: `ConcurrentRequestsTest` (4 tests: the same ISBN by 4 requests at once, two adds, five adds, and
  the stock check on the whole line) and `BookServiceIsbnRaceTest` (the exact moment of the race, with no threads).
  Check: with the lock in `CartService.add` taken out, 3 of the 4 concurrent tests fail with 500, so they do test the fix.
- **Test result:** backend `./mvnw test`: 205 tests, 0 failures (was 196). Line coverage (JaCoCo) **95.25 %** (823 of
  864 lines; branches 90.73 %). Frontend `npm test`: 23 tests, 0 failures (was 12). `npm run build`: passed (type
  check and Vite build). Redocly lint of `docs/openapi.yaml`: valid, 12 warnings (same as before, style only).

### Found but not changed (needs a decision)

1. **Confirmation screen on a paid cart.** After a payment the cart is empty, so `CartPage` returns the "Your cart is
   empty" page before it reaches `ConfirmationModal`; the "Your purchase ... is successful" screen is not shown when the
   paid books were the whole cart (checked with a test). This was already so when the whole cart was emptied.
2. **`BuyAgainService`** adds books to the cart without the lock that `CartService.add` now has. Two buy-again requests
   of the same user at the same moment could still give a 500. Not part of the 13 points.

- **Next step:** Decide the two points above, then full project verification or deployment.

## Code review fixes, follow-up - Confirmation screen and the cart lock in Buy Again

For both points a test that fails was written first, and then the fix.

- **1. Confirmation screen after a payment (frontend).**
  - Cause: after a payment the paid books left the cart, so `CartPage` returned the "Your cart is empty" page before it
    reached `ConfirmationModal`. The screen was never shown when the paid books were the whole cart (this was so
    before the 13 fixes as well).
  - Fix: `CartPage` builds the confirmation once (`confirmation`) and shows it on every page it can return: the normal
    page, the empty-cart page and the loading page. It stays until the customer presses "Continue your Shopping", which
    closes it and goes to the home page. It shows the books, the total paid and the delivery date.
  - My Orders (Continue to Pay): `OrdersPage` was already right (the modal is not behind an early return). A test now
    covers it, so it stays that way.
  - Tests (`CartFixes.test.tsx`, 3 new): the cart page shows the confirmation with books, total and date, keeps it after
    the cart is read again, and after "Continue your Shopping" shows "Your cart is empty."; the same when reading the
    cart again fails; My Orders shows it and keeps it. Before the fix the two cart-page tests failed.
- **2. `BuyAgainService` and the lock (backend).**
  - Cause: Buy Again read the cart line and then made or changed it without the lock that `CartService.add` has. Two
    requests of the same user at the same moment could both find no line and both insert it; the second one broke the
    unique key `(user_id, book_id)` and gave 500.
  - Fix: `buyAgain` first takes the user row with `UserRepository.findForUpdate` (the same lock as `CartService.add`)
    and uses that user for new lines. A Buy Again and an add to cart of the same user now also wait for each other.
  - Tests (`ConcurrentRequestsTest`, 3 new): two Buy Again at once (both 200, one line, summed quantity); Buy Again
    and an add of the same book at once (one line, summed quantity); the stock of the whole line is still checked (one
    200 and one 409 `NOTHING_ADDED`). Before the fix all 3 failed.
  - Check of other places: only `CartService.add` and `BuyAgainService` make cart lines (searched `new CartItem(` and
    `cartItems.save` in `src/main`). Both take the lock now. `CartService.update` and `delete` change a line that
    exists and add none, so they cannot break the unique key. `PaymentService` only removes lines; it locks the order.
- **Test result:** backend `./mvnw test`: 208 tests, 0 failures (was 205). Line coverage (JaCoCo) **95.15 %** (824 of
  866 lines; branches 90.73 %); the 2 new lines not covered are the "user not found" branch of `buyAgain`, which a
  signed-in token cannot reach. Frontend `npm test`: 26 tests, 0 failures (was 23). `npm run build`: passed.
- **Next step:** Full project verification or deployment.

## Step 10 - README

- **Done:** Wrote `README.md` (it was one line). It starts with a numbered index with links, and has: purpose and
  features (F1 to F15), a Mermaid architecture diagram and a Mermaid data model diagram, set-up for Windows and Mac
  (Java 21, Node.js 20.19+, PostgreSQL with `bookstore` and `bookstore_test`, `.env`), how to run the backend
  (port 8081), the user interface (`frontend/`) and all the tests, how to open Swagger and sign in, the payment test
  values (`tok_success`, `tok_decline`) and the coupon `BOOK100`, a table of the 29 endpoints with a link to
  `docs/openapi.yaml`, security decisions, test results, known limits and future work, troubleshooting, a list of
  the documents, and the section "How I used IBM Bob" exactly as written by the owner (including its original line
  break and spacing). No code was changed.
- **Decisions:** The example database user is `bookworm` and is the owner of both databases, so Flyway can create
  tables on any PostgreSQL version. Windows commands use `.\mvnw.cmd` (PowerShell), Mac commands use `./mvnw`.
  No password, token or secret is in the file (only placeholders). The "future work" part lists moving the sample data
  out of `V2__sample_data.sql` into a separate script.
- **Problems:** None. Port 8081 was already used by a backend that was running on the laptop, so the extra
  `spring-boot:run` for the check stopped with "port in use" (this is in the Troubleshooting table); the running one
  answered `/api/books`, `/swagger-ui.html` and `/openapi.yaml` with 200.
- **Test result:** Commands checked on this Windows machine: `.\mvnw.cmd -v` (Java 21), `.\mvnw.cmd test`: 208 tests,
  0 failures, line coverage 95.15 % (824 of 866 lines, from `jacoco.csv`); `npm test` in `frontend`: 26 tests, 0
  failures. The Mac commands (`brew`, `./mvnw`, `openssl`, `export`) were not run (no Mac here); the Homebrew
  formula names `openjdk@21` and `postgresql@17` were checked on formulae.brew.sh.
- **Next step:** Full project verification or deployment.
