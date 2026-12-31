# Book Worm

An e-commerce bookstore. Customers browse books, fill a cart, check out and pay (the payment is
simulated). Admins add, change and remove books. The project has a Spring Boot REST API, a React user
interface and a PostgreSQL database, and it was built step by step starting from the OpenAPI specification.

## Index

1. [Purpose and features](#purpose-and-features)
2. [Architecture](#architecture)
3. [Data model](#data-model)
4. [Set up your computer](#set-up-your-computer)
   - [4.1 Install Java 21](#41-install-java-21)
   - [4.2 Install Node.js](#42-install-nodejs)
   - [4.3 Install PostgreSQL and create both databases](#43-install-postgresql-and-create-both-databases)
   - [4.4 Get the code and create the .env file](#44-get-the-code-and-create-the-env-file)
5. [Run the project](#run-the-project)
   - [5.1 Start the backend (port 8081)](#51-start-the-backend-port-8081)
   - [5.2 Start the user interface](#52-start-the-user-interface)
   - [5.3 Run all the tests](#53-run-all-the-tests)
6. [Open Swagger and sign in](#open-swagger-and-sign-in)
7. [Test values for payment and coupon](#test-values-for-payment-and-coupon)
8. [API endpoints](#api-endpoints)
9. [Security decisions](#security-decisions)
10. [Test results](#test-results)
11. [Known limits and future work](#known-limits-and-future-work)
12. [Troubleshooting](#troubleshooting)
13. [Project documents and folders](#project-documents-and-folders)
14. [How I used IBM Bob](#how-i-used-ibm-bob)

---

## Purpose and features

**Purpose:** a complete small bookstore, from the catalogue to a paid and cancellable order, with a clear API
contract (`docs/openapi.yaml`) and a user interface that uses it.

| # | Feature | Who | Rule |
| --- | --- | --- | --- |
| F1 | Register, sign in, sign out | Everyone | A new customer starts with 100 gift points |
| F2 | Browse categories and brands | Everyone | A brand is the book's publisher |
| F3 | Search, filter and sort books | Everyone | Filter by category, brand, language, format and price range |
| F4 | Book details | Everyone | Price in rupees and an estimated delivery date |
| F5 | Related books | Everyone | Books that share a category, without the book itself |
| F6 | Bestsellers and new launches | Everyone | By copies sold, and by launch date |
| F7 | Recommendations | Customer | From the categories of past confirmed orders; bestsellers if there are none |
| F8 | Cart | Customer | Add, change quantity, remove |
| F9 | Delivery addresses | Customer | Save, choose, change, delete |
| F10 | Checkout totals | Customer | Subtotal + tax + delivery - discount - gift points, never below zero |
| F11 | Coupon and gift points | Customer | 1 point = 1 rupee |
| F12 | Payment and confirmation | Customer | Credit card, debit card, UPI or wallet; simulated |
| F13 | Order history and Buy Again | Customer | Buy Again adds the available books to the cart |
| F14 | Cancel an order | Customer | Within 48 hours of confirmation; stock and points are returned |
| F15 | Add, change and remove books | Admin | A removed book is hidden, so past orders still work |

More detail and the assumptions are in [`docs/FEATURES.md`](docs/FEATURES.md).

**Tech stack:** Java 21, Spring Boot 4.1 (Maven Wrapper), Spring Data JPA, Spring Security, Flyway,
springdoc-openapi, PostgreSQL, React 19 with TypeScript and Vite.

[Back to the index](#index)

---

## Architecture

```mermaid
flowchart LR
    User["Customer or admin<br/>(web browser)"]

    subgraph FE["frontend/ - React + TypeScript + Vite (port 5173)"]
        Pages["Pages: catalogue, book, cart,<br/>checkout, payment, orders"]
        Client["Typed API client<br/>(src/api/client.ts)"]
        Pages --> Client
    end

    subgraph BE["Spring Boot backend (port 8081)"]
        Sec["Security filter<br/>(JWT bearer token)"]
        Ctl["controller"]
        Svc["service"]
        Repo["repository (Spring Data JPA)"]
        Ent["entity"]
        Sec --> Ctl --> Svc --> Repo --> Ent
    end

    Swagger["Swagger UI<br/>/swagger-ui.html<br/>shows docs/openapi.yaml"]
    DB[("PostgreSQL<br/>bookstore")]
    Flyway["Flyway migrations<br/>V1 schema, V2 sample data"]
    Env[".env file<br/>(secrets, not committed)"]

    User --> Pages
    User --> Swagger
    Client -- "/api (Vite proxy)" --> Sec
    Swagger -- "/api" --> Sec
    Repo --> DB
    Flyway -- "runs at start-up" --> DB
    Env -. "read at start-up" .-> BE
```

How a request flows: the browser calls `/api/...` on the Vite server (port 5173), which forwards it to the
backend on port 8081. The security filter reads the bearer token, the controller checks the input, the
service holds the rules (prices, tax, stock, points, payment), and the repository talks to PostgreSQL.
The backend and Swagger UI are one application; the user interface is a separate app in `frontend/`.

Backend code is in `src/main/java/com/bookworm/bookstore/` (packages `controller`, `service`, `repository`,
`entity`, `dto`, `config`, `exception`). Flyway scripts are in `src/main/resources/db/migration/`.

[Back to the index](#index)

---

## Data model

```mermaid
erDiagram
    users ||--o{ addresses : saves
    users ||--o{ cart_items : has
    users ||--o{ orders : places
    brands ||--o{ books : publishes
    books ||--o{ book_categories : "is in"
    categories ||--o{ book_categories : groups
    books ||--o{ cart_items : "added as"
    books ||--o{ order_items : "bought as"
    orders ||--|{ order_items : contains
    orders ||--o{ payments : "paid by"

    users {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar role "CUSTOMER or ADMIN"
        int gift_points "default 100"
    }
    addresses {
        bigint id PK
        bigint user_id FK
        varchar address_line
        varchar pin_code
    }
    brands {
        bigint id PK
        varchar name UK
    }
    categories {
        bigint id PK
        varchar name UK
    }
    books {
        bigint id PK
        varchar isbn UK
        varchar title
        bigint brand_id FK
        numeric price
        int stock
        int copies_sold
        boolean active "false hides the book"
    }
    book_categories {
        bigint book_id PK
        bigint category_id PK
    }
    cart_items {
        bigint id PK
        bigint user_id FK
        bigint book_id FK
        int quantity
    }
    orders {
        bigint id PK
        bigint user_id FK
        varchar status "PENDING_PAYMENT, CONFIRMED, CANCELLED"
        numeric subtotal
        numeric tax
        numeric discount
        int points_used
        numeric total
        timestamptz confirmed_at
    }
    order_items {
        bigint id PK
        bigint order_id FK
        bigint book_id FK
        varchar title "copied"
        numeric unit_price "copied"
        int quantity
    }
    payments {
        bigint id PK
        bigint order_id FK
        varchar method
        varchar status "SUCCESS, DECLINED, REFUNDED"
        numeric amount
        varchar reference UK
    }
    coupons {
        bigint id PK
        varchar code UK
        numeric discount_amount
        timestamptz expires_at
        boolean active
    }
    revoked_tokens {
        varchar token_id PK
        timestamptz expires_at
    }
```

- `coupons` and `revoked_tokens` stand alone. An order keeps a copy of the coupon code it used.
- An order copies the shipping address, the book titles and the prices, so later changes do not change old orders.
- Books are hidden (`active = false`), never deleted.
- Money is `numeric(10,2)` in Indian rupees. Stock and gift points cannot go below zero (database checks).
- An order can have several `DECLINED` payments, but only one `SUCCESS` or `REFUNDED` (a partial unique index).
- Card numbers and CVV codes are never stored.

All columns, rules and the sample data are in [`docs/DATA_MODEL.md`](docs/DATA_MODEL.md). The tables are created by
`V1__create_schema.sql`.

[Back to the index](#index)

---

## Set up your computer

You need four things: **Java 21**, **Node.js 20.19 or newer**, **PostgreSQL** with two empty databases, and a
**`.env`** file. Commands for Windows use PowerShell. Commands for Mac use Terminal (zsh).

> **Note:** the Windows steps were run and checked on a Windows machine. The **Mac steps have not been tested**
> (no Mac was available). If a Mac command does not work, check it against the tool's own documentation.

### 4.1 Install Java 21

**Windows**

1. Install a Java 21 JDK, for example Eclipse Temurin 21 from <https://adoptium.net/>.
2. Open a new PowerShell window and set `JAVA_HOME` to the folder where the JDK was installed (change the path to
   yours). This sets it for the current window only; to keep it, add it in *System Properties > Environment
   Variables*.

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21-your-folder"
   ```

**Mac**

```bash
brew install openjdk@21
sudo ln -sfn "$(brew --prefix openjdk@21)/libexec/openjdk.jdk" /Library/Java/JavaVirtualMachines/openjdk-21.jdk
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
```

(Without Homebrew, install any Java 21 JDK, then run only the `export` line.)

Check it later with the Maven Wrapper (step 4.4); its output must show a line `Java version: 21...`.

> The Maven build needs `JAVA_HOME` to point to JDK 21. If your default `java` is another version, Maven fails
> until `JAVA_HOME` is set.

### 4.2 Install Node.js

Node.js **20.19 or newer** is needed for the user interface.

- **Windows:** install the LTS version from <https://nodejs.org/>.
- **Mac:** `brew install node`, or the installer from <https://nodejs.org/>.

Check: `node -v` and `npm -v`.

### 4.3 Install PostgreSQL and create both databases

The app uses two databases on `localhost:5432`:

| Database | Used by |
| --- | --- |
| `bookstore` | The running application |
| `bookstore_test` | The automated tests only (the tests never touch `bookstore`) |

**Install PostgreSQL**

- **Windows:** use the installer from <https://www.postgresql.org/download/windows/>. Remember the password you give
  to the `postgres` user. Keep the default port 5432.
- **Mac:**

  ```bash
  brew install postgresql@17
  brew services start postgresql@17
  export PATH="$(brew --prefix postgresql@17)/bin:$PATH"
  ```

**Create a database user and both databases**

Open `psql` as the administrator:

- **Windows:** start *SQL Shell (psql)* from the Start menu, or run (change `17` to your version)
  `& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres`
- **Mac:** `psql postgres`

Then run these three statements. Replace `your_database_password` with a password you choose; you will write
the same password in `.env`.

```sql
CREATE USER bookworm WITH PASSWORD 'your_database_password';
CREATE DATABASE bookstore OWNER bookworm;
CREATE DATABASE bookstore_test OWNER bookworm;
```

Leave `psql` with `\q`. You do not create any tables: the application creates them (Flyway) the first time it
starts, and the tests create them in `bookstore_test`.

### 4.4 Get the code and create the .env file

1. Open a terminal in the project root (the folder that has `pom.xml`, `mvnw` and `frontend/`).
2. Copy the example file:

   - **Windows:** `Copy-Item .env.example .env`
   - **Mac:** `cp .env.example .env`

3. Open `.env` in an editor and replace every placeholder:

   | Variable | What to write |
   | --- | --- |
   | `DB_URL` | Keep `jdbc:postgresql://localhost:5432/bookstore`, or remove the line (the same value is the default) |
   | `DB_USERNAME` | The database user, `bookworm` if you followed 4.3 |
   | `DB_PASSWORD` | The password you chose in 4.3 |
   | `JWT_SECRET` | A long random text of **at least 32 characters** (the app refuses to start with a shorter one) |
   | `ADMIN_EMAIL` | The email of the admin account that is created at the first start |
   | `ADMIN_PASSWORD` | A strong password for that admin account |

   To make a random `JWT_SECRET`:

   - **Windows (PowerShell):**

     ```powershell
     $b = New-Object byte[] 48; [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
     ```

   - **Mac:** `openssl rand -base64 48`

4. Never commit `.env` and never share it: it is listed in `.gitignore`. Both the application and the backend
   tests read it from the project root, so always start Maven from that folder.

Check Java and the Maven Wrapper:

- **Windows:** `.\mvnw.cmd -v`
- **Mac:** `./mvnw -v` (if you get "permission denied", run `chmod +x mvnw` once)

The output must show `Java version: 21...`. The first run downloads Maven 3.9.11 (and later the libraries), so it
needs the internet.

[Back to the index](#index)

---

## Run the project

Run each command in the folder shown. In the commands below, **Windows** uses `.\mvnw.cmd` and **Mac** uses
`./mvnw`.

### 5.1 Start the backend (port 8081)

In the project root:

- **Windows:** `.\mvnw.cmd spring-boot:run`
- **Mac:** `./mvnw spring-boot:run`

At the first start Flyway creates the tables in `bookstore` and loads the sample data (9 books, 23 categories,
3 brands, the coupon `BOOK100`). The admin user from `.env` is created if it does not exist yet. The backend is
ready when the log shows that it started on port **8081**. Keep this window open.

Quick check in a browser: <http://localhost:8081/api/books> returns a list of books.

### 5.2 Start the user interface

Open a **second** terminal in the `frontend` folder (the backend must be running):

```bash
cd frontend
npm install
npm run dev
```

`npm install` is needed only once. Then open <http://localhost:5173>. The browser calls `/api` on port 5173 and
Vite sends it to the backend on port 8081 (`frontend/vite.config.ts`), so start the backend first.

To make a production build (type check and Vite build, output in `frontend/dist/`): `npm run build`.

**First walk through:** register a customer, sign in, open a book, press *Add to Cart*, open the cart, choose
or add an address, enter `BOOK100`, press *Pay Now* and use a test value from
[Test values for payment and coupon](#test-values-for-payment-and-coupon). You will find the order in *My Orders*.

### 5.3 Run all the tests

Both PostgreSQL databases must exist (step 4.3) and `.env` must be filled in.

**Backend** (from the project root; uses the `bookstore_test` database only):

- **Windows:** `.\mvnw.cmd test`
- **Mac:** `./mvnw test`

The test run also writes the JaCoCo line-coverage report to `target/site/jacoco/index.html` (the numbers are in
`target/site/jacoco/jacoco.csv`). The backend does not need to be running, and the tests use no network port.

**Frontend** (from the `frontend` folder; run `npm install` once first):

```bash
npm test
```

This runs the Vitest component tests. They do not need the backend or a database.

[Back to the index](#index)

---

## Open Swagger and sign in

1. Start the backend (5.1).
2. Open <http://localhost:8081/swagger-ui.html>. It shows our contract, `docs/openapi.yaml`, with the server
   `/api` (so *Try it out* calls `http://localhost:8081/api`).
3. Get a token. Choose one:
   - **As a customer:** open `POST /auth/register`, press *Try it out*, send a body like the one below, then open
     `POST /auth/login` and send the same email and password.

     ```json
     {
       "firstName": "Asha",
       "lastName": "Rao",
       "email": "asha@example.com",
       "password": "choose-a-password"
     }
     ```

   - **As the admin:** open `POST /auth/login` and send `ADMIN_EMAIL` and `ADMIN_PASSWORD` from your `.env`.
     Only the admin can use `POST /books`, `PUT /books/{id}` and `DELETE /books/{id}`.
4. In the login answer, copy the value of `accessToken`.
5. Press the **Authorize** button at the top of the page, paste the token **without the word "Bearer"**, press
   *Authorize*, then *Close*. The padlocks are now closed.
6. Open any endpoint, press *Try it out* and *Execute*. The token stays after a page reload. It is valid for
   1 hour (`expiresIn` is 3600); after that, sign in again. `POST /auth/logout` makes the token invalid at once.

The contract itself is also served at <http://localhost:8081/openapi.yaml>.

[Back to the index](#index)

---

## Test values for payment and coupon

Payment is **simulated**. No card number or CVV is ever sent, accepted or stored. The payment request has only a
method and a test token:

| Field | Allowed values |
| --- | --- |
| `method` | `CREDIT_CARD`, `DEBIT_CARD`, `UPI`, `WALLET` |
| `token` | `tok_success` or `tok_decline` |

| Test token | What happens |
| --- | --- |
| `tok_success` | Payment is `SUCCESS` and the order becomes `CONFIRMED`. Stock goes down, copies sold go up, gift points are used, and the paid books leave the cart. |
| `tok_decline` | Payment is `DECLINED` (the answer is still `201`). The order stays `PENDING_PAYMENT`, nothing else changes, and you can pay again. |

Example for `POST /api/orders/{id}/payments`:

```json
{ "method": "UPI", "token": "tok_success" }
```

In the user interface, the payment window has the same choices: a payment method and the test outcome
`tok_success` or `tok_decline`.

**Coupon:** `BOOK100` takes **100 rupees** off the order. It is not case sensitive and it expires on
2027-12-31. Enter it in the cart (user interface) or send it as `couponCode` to `POST /checkout/quote` and
`POST /orders`.

**Gift points:** every new customer has 100 points (1 point = 1 rupee). Use them with `pointsToUse`. The discount
is applied first, then the points.

**Worked example** (sample data): *Joy of Minimalism* (149.00) + *The Path to Success* (359.00) with `BOOK100`:
subtotal 508.00, tax (12 percent) 60.96, discount 100.00, total **468.96**.

An order can be cancelled only when it is `CONFIRMED`, and only within 48 hours of the payment. Cancelling returns
the stock and the gift points and marks the payment `REFUNDED`.

[Back to the index](#index)

---

## API endpoints

The full contract (request and response bodies, error codes, examples) is in
**[`docs/openapi.yaml`](docs/openapi.yaml)**. All paths below start with `/api`. There are 29 endpoints.

Access: **Guest** = no token needed. **Signed in** = a valid bearer token (customer or admin). **Admin** = a token
with the `ADMIN` role (a customer gets `403`).

| Method | Path | Access | What it does |
| --- | --- | --- | --- |
| POST | `/auth/register` | Guest | Create a customer account (100 gift points) |
| POST | `/auth/login` | Guest | Sign in; returns the bearer token |
| POST | `/auth/logout` | Signed in | Sign out; the token stops working |
| GET | `/categories` | Guest | List all categories |
| GET | `/brands` | Guest | List all brands |
| GET | `/books` | Guest | Search, filter, sort and page the books |
| POST | `/books` | Admin | Add a book |
| GET | `/books/bestsellers` | Guest | Books with most copies sold |
| GET | `/books/new-launches` | Guest | Newest books by launch date |
| GET | `/books/{id}` | Guest | Book details |
| PUT | `/books/{id}` | Admin | Change a book |
| DELETE | `/books/{id}` | Admin | Remove (hide) a book |
| GET | `/books/{id}/related` | Guest | Related books |
| GET | `/recommendations` | Signed in | Recommendations from the order history |
| GET | `/cart` | Signed in | Get my cart |
| POST | `/cart/items` | Signed in | Add a book to the cart |
| PUT | `/cart/items/{id}` | Signed in | Change the quantity of a cart line |
| DELETE | `/cart/items/{id}` | Signed in | Remove a cart line |
| GET | `/addresses` | Signed in | List my saved addresses |
| POST | `/addresses` | Signed in | Save a new address |
| PUT | `/addresses/{id}` | Signed in | Change a saved address |
| DELETE | `/addresses/{id}` | Signed in | Delete a saved address |
| POST | `/checkout/quote` | Signed in | Calculate the checkout totals (changes nothing) |
| POST | `/orders` | Signed in | Create an order from the cart (`PENDING_PAYMENT`) |
| GET | `/orders` | Signed in | My order history, newest first |
| GET | `/orders/{id}` | Signed in | Order details |
| POST | `/orders/{id}/payments` | Signed in | Pay for an order (simulated) |
| POST | `/orders/{id}/cancel` | Signed in | Cancel a confirmed order (within 48 hours) |
| POST | `/orders/{id}/buy-again` | Signed in | Add the books of an old order to the cart |

Lists use `page` (from 1) and `size` (default 20, at most 100). Every error uses one JSON format
(`ErrorResponse`) with a code such as `VALIDATION_FAILED` or `INSUFFICIENT_STOCK`.

[Back to the index](#index)

---

## Security decisions

- **Passwords:** hashed with BCrypt. A password or hash is never in a response, a token or a log line, and the request
  objects hide the password in `toString`. A password has 8 to 72 characters.
- **Sign-in token:** a JWT signed with HS256 using `JWT_SECRET` (at least 32 characters, read from `.env`). It lasts
  1 hour, has no extra time after expiry and has a unique id. Logout stores only that id and the expiry in
  `revoked_tokens`, and a revoked token is rejected.
- **Login does not reveal accounts:** a wrong password and an unknown email give the same `401`, and the password
  check takes about the same time for both.
- **Roles:** registration always creates a `CUSTOMER`; a request that tries to set a `role` is rejected. Only `ADMIN`
  can create, change or remove books. The admin account comes from `.env` and is created only if it does not exist.
- **Own data only:** every query uses the user id from the token. Another user's cart line, address or order gives
  `404`, so the API does not reveal that it exists.
- **The server calculates all money:** a request cannot send a price, tax, discount or total (such a body gives
  `400`). The quote and the order use the same calculation.
- **Strict requests:** unknown fields and wrong types (for example `"quantity":"1"` or `1.5` for an integer) give
  `400`, as the contract says.
- **Simulated payment only:** only a method and a test token are accepted. A card number or CVV is rejected and never
  stored.
- **Stock and gift points never go negative:** payment and cancel run in one transaction with a row lock on the
  order and conditional updates, so two payments at the same moment cannot sell the last copy twice or spend the
  same points twice. Cart and Buy Again lock the user row, so two requests at once cannot break the cart.
- **Database checks:** the database also enforces the limits (checks, unique keys, a partial unique index for
  payments). Hibernate only validates the schema; Flyway owns it.
- **Stateless API:** no session and no cookie, so CSRF protection is switched off on purpose. Only the documented
  public endpoints and Swagger need no token.
- **Secrets:** passwords, the JWT secret and the admin account are only in `.env`, which is never committed.
- **User interface:** the token and the user are kept in `sessionStorage` (cleared when the tab is closed). A `401`
  clears them. The interface never calculates money; it shows what the server returns.

[Back to the index](#index)

---

## Test results

| Area | Result |
| --- | --- |
| Backend (`mvnw test`, database `bookstore_test`) | **208 tests, 0 failures** |
| Frontend (`npm test`, Vitest) | **26 tests, 0 failures** |
| Backend line coverage (JaCoCo) | **95.15 %** (824 of 866 lines; branches 90.73 %) |

- The 40 written test cases in [`docs/TEST_CASES.md`](docs/TEST_CASES.md) are each linked to an automated test.
- The two lines in `buyAgain` that are not covered are the "user not found" branch, which a signed-in token cannot reach.
- `npm run build` (type check and Vite build) passes.
- In Step 8 the running API was also checked with 254 requests (every documented status of every endpoint and invalid
  input) against `docs/openapi.yaml`.

To see the numbers yourself, run the tests (5.3) and open `target/site/jacoco/index.html`.

[Back to the index](#index)

---

## Known limits and future work

Not built yet:

- **Wishlist**
- **Reviews and ratings**
- **Writer (author) pages**
- **Returns**
- **Store setup and policies**
- **Cloud deployment** (the app runs locally only)
- **A real payment gateway** (payment is simulated with test tokens)
- **Sample data separate from the main migrations:** today the sample books, categories, brands and the `BOOK100`
  coupon are in the Flyway migration `V2__sample_data.sql`, so every new database gets them. They should move to a
  separate, optional script so that a production database starts clean.

Other limits to know:

- There are no admin endpoints for coupons, brands or categories; they come from the sample data.
- A removed book cannot be restored (it is hidden for good).
- The language filter in the user interface is built from the first 100 books, because the API has no language list.
- Springdoc also generates a document at `/v3/api-docs`; it is poorer than the contract. `docs/openapi.yaml` is the
  contract, and Swagger UI shows it.
- "Bestsellers" counts all copies sold, not only this month's.
- Delivery is free and the tax rate is a fixed setting (`app.tax-rate=0.12` in `application.properties`).

[Back to the index](#index)

---

## Troubleshooting

| Problem | What to check |
| --- | --- |
| Maven fails or says the Java version is wrong | `JAVA_HOME` must point to JDK 21 (`.\mvnw.cmd -v` or `./mvnw -v` shows the version) |
| `Could not resolve placeholder ...` at start | A value is missing in `.env`; the file must be in the project root and have all six variables |
| `JWT_SECRET must be at least 32 characters long` | Use a longer secret |
| Connection refused or password authentication failed | PostgreSQL is not running, or `DB_USERNAME`/`DB_PASSWORD` in `.env` do not match the user from step 4.3 |
| `database "bookstore" does not exist` (or `bookstore_test`) | Create both databases (step 4.3) |
| Port 8081 is already in use | Stop the other program. The port is `server.port` in `src/main/resources/application.properties`; if you change it, also change the proxy in `frontend/vite.config.ts` |
| The user interface shows errors loading books | The backend is not running; start it first (5.1) |
| `./mvnw: Permission denied` (Mac) | Run `chmod +x mvnw` once |

[Back to the index](#index)

---

## Project documents and folders

| Path | What it is |
| --- | --- |
| [`docs/openapi.yaml`](docs/openapi.yaml) | The API contract |
| [`docs/DATA_MODEL.md`](docs/DATA_MODEL.md) | The database tables, rules and sample data |
| [`docs/FEATURES.md`](docs/FEATURES.md) | The features, future work and assumptions |
| [`docs/TEST_CASES.md`](docs/TEST_CASES.md) | The 40 test cases and the automated test for each |
| [`docs/PROGRESS.md`](docs/PROGRESS.md) | Log of every step |
| [`AGENTS.md`](AGENTS.md) | Working rules for the AI assistant |
| `src/main/java/com/bookworm/bookstore/` | Backend code |
| `src/main/resources/db/migration/` | Flyway scripts |
| `src/test/` | Backend tests |
| `frontend/` | React user interface |
| `.env.example` | Template for the `.env` file |

[Back to the index](#index)

---

## How I used IBM Bob

- Planning: I started from an AI-assisted draft of the data model, and used another AI assistant to
  structure my requirements into detailed prompts. Bob generated the OpenAPI specification. I
  answered its seven open questions and corrected a missed coupon box before any code.
- Project context: I kept the working rules in AGENTS.md and a log in docs/PROGRESS.md, so that
  each new Bob conversation continued with the same context.
- Development: I built the backend with Bob in four steps and the user interface in two.
- Testing: I generated 40 test cases with the ICA agent "Generate Test Cases and Test Scripts", and
  Bob mapped them to automated tests and wrote the missing ones.
- Code review: Bob's "/review" raised 21 findings. I fixed 13 and dismissed 8 with reasons. The most
  critical one was that a wrong coupon could block the checkout.
- Corrections: All the tests had passed, but I found a duplicate order bug by using the
  application. Closing the payment window and clicking Pay Now again created a second unpaid
  order. Bob fixed it and added tests for it.

[Back to the index](#index)
