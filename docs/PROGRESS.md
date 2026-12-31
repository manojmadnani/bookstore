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
