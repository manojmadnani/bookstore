# AGENTS.md

## Purpose
Book Worm: an e-commerce bookstore where customers browse, buy and pay (simulated) for books.
Built step by step, starting from the OpenAPI specification.

## Tech stack
Java 21, Spring Boot 4.1 (Maven Wrapper), Spring Data JPA, Spring Security, Flyway, springdoc-openapi,
PostgreSQL, React.

## Folder structure
- Backend: in the project root. Code in `src/main/java/com/bookworm/bookstore/` (packages `controller`,
  `service`, `repository`, `entity`, `dto`, `config`, `exception`). Flyway scripts in
  `src/main/resources/db/migration/`.
- User interface: `frontend/`.
- Documents: `docs/`.

## Documents to follow
- `docs/openapi.yaml` - the API contract.
- `docs/DATA_MODEL.md` - the database.
- `docs/FEATURES.md` - the features and assumptions.

## Commands
- Needs JDK 21 (`JAVA_HOME`). Copy `.env.example` to `.env` and fill it in (`.env` is never committed).
- Create the PostgreSQL databases `bookstore` and `bookstore_test` first.
- Run: `./mvnw spring-boot:run`. Test: `./mvnw test` (uses `bookstore_test` only). It also writes the JaCoCo line-coverage
  report to `target/site/jacoco/index.html` (numbers in `target/site/jacoco/jacoco.csv`).
- API docs: http://localhost:8081/swagger-ui.html shows `docs/openapi.yaml` (the Maven build copies it to `/openapi.yaml`;
  there is only one copy in the repository). Authorize with the token from `POST /api/auth/login`.
- User interface (needs Node.js 20.19 or newer; run in `frontend/`): `npm install` once, then `npm run dev` (open
  http://localhost:5173; `/api` goes to the backend on port 8081 through the Vite proxy, so start the backend first).
  Test: `npm test` (runs Vitest component tests). Production build: `npm run build` (type check and Vite build, output in `frontend/dist/`).



## Working rules
- Read `docs/PROGRESS.md` at the start of each step. Update it at the end of each step.
- Do only the step that was asked for.
- Never put a secret (password, key, token) in any file.
- Run the tests and show the result.
- Ask before adding any other feature.
