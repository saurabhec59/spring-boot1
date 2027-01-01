# User Management REST API

A Spring Boot REST API for user management with JWT authentication, refresh-token rotation, and role-based access control. It is tested against a real PostgreSQL instance, built and published by CI, and deployed live.

**Live demo (Swagger UI):** [https://sb-sde-app.onrender.com/swagger-ui.html](https://sb-sde-app.onrender.com/swagger-ui.html)
`POST /users` and `POST /auth/login` are public, so you can create a user and log in from the page. The demo runs on a free tier: the first request after inactivity can take 1–2 minutes while the instance wakes up.

---

## Highlights

- **Short-lived access token + rotating refresh token.** The access JWT lasts 1 hour. The refresh token lasts 7 days, is sent as an `HttpOnly`, `Secure`, `SameSite=Strict` cookie scoped to `/auth`, and is stored only as a SHA-256 hash.
- **Refresh-token reuse detection.** Each refresh rotates the token. If a rotated (already-used) token is presented again, all of that user's refresh tokens are revoked.
- **Authorization.** `USER` can access only their own account and `ADMIN` can access all accounts, enforced with `@PreAuthorize`. Clients cannot set a role at signup. Passwords are hashed with BCrypt.
- **Clear 401 vs 403 contract.** A missing or invalid token returns `401`. An authenticated user without permission gets `403`.
- **Three test layers.** Unit tests (Mockito), controller slice tests (MockMvc with the security chain), and integration tests (REST Assured against a real PostgreSQL via Testcontainers). Coverage is measured with JaCoCo (~97%).
- **Build once, configure per environment.** CI runs all tests and builds a Docker image on every push. Merges to `master` publish the image to GHCR, tagged by commit SHA. Render runs that same image, and all config is injected through environment variables.
- **Schema managed by Flyway.** Migrations are versioned and immutable, and Hibernate never modifies the schema.

---

## Tech Stack

Java 21 · Spring Boot 4.1 · Spring Security · Spring Data JPA / Hibernate · PostgreSQL 15 · Flyway · jjwt · JUnit 5 / Mockito · Testcontainers · REST Assured · springdoc-openapi · Docker · GitHub Actions · GHCR · Render

---

## Architecture

```
git push ──► GitHub Actions: ./mvnw clean verify ──► docker build
                                                        │ (master only)
                                                        ▼
                                          ghcr.io/<owner>/sb-sde-app:<sha>
                                                        │
                                                        ▼
                        Render Web Service (container) ──► Render managed PostgreSQL
                               env: DB_*, DB_SSLMODE=require, JWT_SECRET_KEY
```

Deploys to Render are currently triggered manually with the new image SHA.

---

## API

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/users` | Create a user | Public |
| POST | `/auth/login` | Returns an access token in the body and a refresh token as a cookie | Public |
| POST | `/auth/refresh` | Rotates the refresh token and issues a new access token | Refresh cookie |
| POST | `/auth/logout` | Revokes the current refresh token | Refresh cookie |
| GET | `/users` | List users (paginated, sortable) | ADMIN |
| GET | `/users/{id}` | Get a user | ADMIN or self |
| PATCH | `/users/{id}` | Update a user | ADMIN or self |
| DELETE | `/users/{id}` | Delete a user | ADMIN or self |

Full request and response schemas are in the [Swagger UI](https://sb-sde-app.onrender.com/swagger-ui.html).

---

## Run Locally

**Prerequisites:** Java 21, Docker

```bash
cp .env.example .env.local      # then uncomment the values
docker compose up -d            # local PostgreSQL on port 5433
./run-local.sh                  # loads .env.local and starts the app on :8080
```

**Tests:**

```bash
./run-tests.sh                  # or: export JWT_SECRET_KEY, then ./mvnw verify
```

Tests don't need the Compose database. Testcontainers starts a fresh PostgreSQL container for each run, and the only env var required is `JWT_SECRET_KEY`.

---

## Configuration

| Variable | Description |
|----------|-------------|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | Database location |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `DB_SSLMODE` | Optional. Defaults to `disable`; set to `require` for the managed cloud DB |
| `JWT_SECRET_KEY` | Base64-encoded HMAC-SHA256 signing key |

Secrets are never committed. `.env.local` is gitignored, and in production every value is set as an environment variable on the host.

---

## Project Structure

```
src/main/java/com/tl/spring_boot1/
├── config/       Security filter chain, password encoder
├── controller/   AuthController, UserController
├── dto/          Request/response DTOs
├── exception/    Custom exceptions + GlobalExceptionHandler
├── model/        JPA entities (User, RefreshToken)
├── repository/   Spring Data repositories
├── security/     JwtAuthenticationFilter
├── service/      AuthService, UserService, RefreshTokenService
└── util/         JwtUtil, RefreshTokenUtil
src/main/resources/db/migration/   Flyway migrations (V1–V3)
src/test/java/...                  unit, slice, and integration tests + test-data builders
```

---

A detailed walkthrough of startup, the test lifecycle, running as a container, and local DB access is in [docs/how_it_works.md](docs/how_it_works.md).
