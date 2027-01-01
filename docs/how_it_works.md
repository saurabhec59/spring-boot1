~~# User Management REST API with JWT Authentication

A Spring Boot REST API with JWT authentication, refresh tokens, role-based authorization, and schema migrations via Flyway. Built as a portfolio project targeting production-grade practices — containerized, published to a container registry by CI, and deployed live to a managed cloud environment.

**🔗 Live demo (Swagger UI):** [https://sb-sde-app.onrender.com/swagger-ui.html](https://sb-sde-app.onrender.com/swagger-ui.html)
*Interactive API docs — `POST /users` and `POST /auth/login` are public, so you can create a user and log in directly from the page. (Hosted on a free tier: the first request after inactivity cold-starts the instance and may take 1–2 minutes; subsequent requests are fast.)*

## Tech Stack

- **Java 21**
- **Spring Boot 4.1.0**
- **Spring Security** — JWT filter chain, role-based access control
- **Spring Data JPA + Hibernate** — database access layer
- **PostgreSQL 15** — primary database
- **Flyway** — schema migration management
- **JWT (jjwt 0.12.6)** — access token generation and validation
- **Testcontainers** — real PostgreSQL container for tests (no mocks)
- **OpenAPI / Swagger UI (springdoc)** — auto-generated interactive API documentation at `/swagger-ui.html`
- **Docker** — multi-environment image (local dev DB via Docker Compose; app packaged as a container image)
- **GitHub Actions** — CI pipeline (build + test) and image publishing to GHCR
- **GitHub Container Registry (GHCR)** — built image published on merge to `master`, tagged by commit SHA
- **Render** — live deployment (web service pulling the image + managed PostgreSQL)
- **Maven** — build tool

---

## Prerequisites

- Java 21 — [Download](https://adoptium.net/)
- Docker Desktop — [Download](https://www.docker.com/products/docker-desktop/)

---

## Local Development Setup

### Step 1 — Clone the repository

```bash
git clone <repo-url>
cd spring-boot1
```

### Step 2 — Create your local environment file

```bash
cp .env.example .env.local
```

Open `.env.local` and uncomment all lines. The default values match the Docker Compose configuration exactly:

```
DB_HOST=localhost
DB_PORT=5433
DB_NAME=spring_dev
DB_USER=postgres
DB_PASSWORD=postgres
JWT_SECRET_KEY=dGVzdC1zZWNyZXQta...
```

> `DB_SSLMODE` is optional locally — it defaults to `disable`, which is correct for the local Docker Postgres (no SSL). It is set to `require` only in the cloud deployment (see [Deployment](#deployment)).

`.env.local` is gitignored — it never gets committed.

### Step 3 — Load environment variables into your shell

```bash
set -a
source .env.local
set +a
```

`set -a` automatically exports every variable defined after it. `set +a` turns that off after sourcing. This makes `DB_HOST`, `DB_PORT`, etc. available as environment variables to any process you start from this terminal — including the Spring Boot app and Maven.

You need to do this every time you open a new terminal. Alternatively use the helper scripts (`./run-local.sh`, `./run-tests.sh`) which do this automatically.

### Step 4 — Start the database

```bash
docker compose up -d
```

**What this does:**

Docker Compose reads `docker-compose.yml` and starts one container:

- Image: `postgres:15`
- Container name: `spring-boot-postgres`
- Host port `5433` → container port `5432` (PostgreSQL always listens on 5432 inside the container; 5433 is the port you use from your machine)
- Named volume `spring-boot1_postgres_data` mounted at `/var/lib/postgresql/data` inside the container — this is why database data persists even after `docker compose down`

On **first startup only**, Docker runs `docker/init-db.sql` which creates the `spring_dev` database. On every subsequent startup, this script is skipped because the volume already has data.

Verify it is running:

```bash
docker compose ps
```

### Step 5 — Start the application

```bash
./mvnw spring-boot:run
```

Or using the helper script which loads env vars and starts in one command:

```bash
./run-local.sh
```

**What happens from this point, step by step:**

1. **Spring Boot starts** — loads `src/main/resources/application.properties`. All `${DB_HOST}`, `${DB_PORT}`, `${DB_NAME}`, `${JWT_SECRET_KEY}` placeholders are resolved from the environment variables you exported in Step 3. The datasource URL is fully parameterized — `jdbc:postgresql://${DB_HOST}:${DB_PORT}/${DB_NAME}?sslmode=${DB_SSLMODE:disable}` — so the **same build** runs against the local DB or a cloud DB purely by changing the injected values. `${DB_SSLMODE:disable}` defaults to `disable` when the variable is unset.

2. **HikariCP opens the connection pool** — connects to `jdbc:postgresql://localhost:5433/spring_dev` using the credentials from env vars. If the database container is not running, the app fails here.

3. **Flyway runs** — checks the `flyway_schema_history` table in `spring_dev`:
    - If the table does not exist (first run after a fresh volume), Flyway creates it and runs all migration files in order: `V1__create_users_table.sql`, `V2__create_refresh_token_table.sql`, etc.
    - If the table exists, Flyway compares checksums of each migration file against what is recorded. If all match and nothing is new, it logs "Schema is up to date" and does nothing.
    - If a new migration file exists (e.g. you added `V3__...`), Flyway runs only that new file.
    - If a previously applied migration file has been edited, Flyway throws a checksum mismatch error and the app refuses to start. Migration files are immutable once applied.

4. **Hibernate initializes** — sets up the JPA entity manager. With `ddl-auto` not set (defaults to `none`), Hibernate does nothing with the schema — Flyway is solely responsible for it.

5. **Spring Security filter chain is configured** — JWT filter registered, endpoint access rules applied.

6. **Tomcat starts on port 8080** — application is ready.

Application is available at `http://localhost:8080`.

---

## Running Tests

```bash
./mvnw test
```

Or:

```bash
./run-tests.sh
```

The suite has three layers:

- **Unit tests** (`*Test`, Surefire) — services and utilities in isolation with Mockito (e.g. `UserServiceTest`, `JwtUtilTest`).
- **Slice tests** (`*Test`, Surefire) — controllers via MockMvc with the security filter chain (`UserControllerTest`, `AuthControllerTest`).
- **Integration tests** (`*IT`, Failsafe — run via `./mvnw verify`) — full `@SpringBootTest` with a real PostgreSQL via Testcontainers and REST Assured hitting a running server (`AuthIT`, `UserIT`, sharing `BaseIntegrationTest`).

Reusable test-data builders / object-mothers live under `src/test/java/.../support/`. Coverage is measured with JaCoCo (~97%).

**Tests do not use the Docker Compose database.** They spin up their own isolated PostgreSQL container automatically via Testcontainers.

**What happens when tests run, step by step:**

1. **Maven Surefire/Failsafe spawns a child JVM** — this is the process that actually runs the tests. Environment variables exported in your shell are inherited by this child process, which is why `JWT_SECRET_KEY` needs to be exported before running tests.

2. **JUnit discovers the test classes** — the `@SpringBootTest` classes (and `BaseIntegrationTest`) carry `@Import(TestcontainersConfig.class)`.

3. **Testcontainers starts Ryuk** — Ryuk is a sidecar container that monitors the test JVM. When the JVM exits for any reason (test done, crash, Ctrl+C), Ryuk detects this and cleans up all containers that were started during the test run. This guarantees no orphaned containers.

4. **Testcontainers pulls and starts `postgres:15`** — on a random available port (e.g. 52572). This container is completely separate from your dev container. It has no volumes, no persisted data, starts completely empty every single run.

5. **`@ServiceConnection` wires the datasource** — Spring Boot reads the connection details (host, random port, credentials) directly from the running container and overrides any datasource configuration in `application.properties` or `src/test/resources/application.properties`. The DB config in test properties is commented out because it is not needed.

6. **Flyway runs migrations** — same as during app startup, but against the fresh empty test container. `flyway_schema_history` does not exist yet, so Flyway creates it and runs all migration files. Every test run starts with a clean, fully migrated schema.

7. **Hibernate initializes** — same as app startup.

8. **Tests execute** — against the real PostgreSQL schema, real constraints, real SQL behavior.

9. **JVM exits → Ryuk cleans up** — the postgres:15 container and Ryuk itself are both removed. No containers left behind.

**In CI (GitHub Actions):**

The exact same flow runs. The `ubuntu-latest` runner has Docker pre-installed. Testcontainers detects Docker via `/var/run/docker.sock` and the flow is identical. No separate database service is configured in the CI pipeline — Testcontainers handles everything.

Only `JWT_SECRET_KEY` is set as an env var in the CI pipeline (required for the Spring context to start). No DB env vars are needed in CI because Testcontainers overrides the datasource completely.

---

## Running as a Container (Docker)

The app is packaged as a container image via the `Dockerfile` (base image `eclipse-temurin:21-jre`, runs as a non-root `appuser`, exposes 8080). The image contains **no configuration** — all config is injected at runtime, so the same image runs in any environment.

### Build the image

```bash
./mvnw clean package          # produce target/spring-boot1-0.0.1-SNAPSHOT.jar
docker build -t sb-sde-app .
```

### Run the image against the local Compose database

The container has its own isolated network — inside it, `localhost` refers to the container itself, **not** your host machine. To reach the Postgres container running on your host (Docker Desktop), use the special host alias `host.docker.internal`, and publish the app's port with `-p`:

```bash
docker run --rm -p 8080:8080 \
  -e DB_HOST=host.docker.internal \
  -e DB_PORT=5433 \
  -e DB_NAME=spring_dev \
  -e DB_USER=postgres \
  -e DB_PASSWORD=postgres \
  -e JWT_SECRET_KEY=dGVzdC1zZWNyZXQta... \
  sb-sde-app
```

The app is then available at `http://localhost:8080`. This is the same config-injection model used in production — only the values change.

---

## Deployment

The project follows a **build → deliver → deploy** pipeline. The same artifact built in CI is what runs in the cloud; configuration is injected per environment.

### 1. Build & deliver (GitHub Actions → GHCR)

`.github/workflows/ci.yaml`:
- On **every** push/PR: runs `./mvnw clean verify` (unit + integration tests) and builds the Docker image — this validates that the image builds on a clean machine.
- On **merge to `master`** only: logs in to GitHub Container Registry and pushes the image, tagged with the commit SHA:
  ```
  ghcr.io/<owner>/sb-sde-app:<commit-sha>
  ```
  (Requires `permissions: packages: write` on the job; authentication uses the built-in `GITHUB_TOKEN`.)

"Build on every branch, publish only from the release branch" keeps un-reviewed code out of the registry.

### 2. Deploy (Render)

The live service is a **Render Web Service** that deploys an *existing image* pulled from GHCR (not built from source), plus a **managed Render PostgreSQL** instance. Configuration is injected as environment variables in the Render dashboard:

| Variable | Value (cloud) | Notes |
|----------|---------------|-------|
| `DB_HOST` | Render internal Postgres hostname | internal network — app and DB are in the same region |
| `DB_PORT` | `5432` | internal port |
| `DB_NAME` | the managed database name | |
| `DB_USER` / `DB_PASSWORD` | from the managed DB's credentials | password set as a secret |
| `DB_SSLMODE` | `require` | Render's managed Postgres requires SSL |
| `JWT_SECRET_KEY` | the signing key | set as a secret |

On first boot, **Flyway runs all migrations against the empty managed database**, creating the schema automatically — no manual DB setup. The service is exposed over HTTPS at the live URL at the top of this README.

**Notes & trade-offs (honest):**
- The app runs on a free instance (0.1 CPU) and **spins down when idle**, so the first request after inactivity cold-starts (~1–2 min). The app is stateless, so spin-down loses no data.
- The free managed database may have a retention/expiry limit — acceptable for a demo; a production setup would use a paid, backed-up managed database.
- Deploys are currently triggered manually (point Render at the new image SHA after a `master` merge). Fully automated continuous deployment (auto-deploy on new image) is a planned next step.

---

## API Endpoints

### Authentication

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/auth/login` | Login — returns access token in body, refresh token as HttpOnly cookie | Public |
| POST | `/auth/refresh` | Rotate refresh token (from cookie) → new access token + new refresh cookie; reuse of a rotated token revokes all tokens for that user | Public (cookie-based) |
| POST | `/auth/logout` | Revoke the current refresh token | Public (cookie-based) |

### Users

| Method | Endpoint | Description | Access |
|--------|----------|-------------|--------|
| POST | `/users` | Create new user | Public |
| GET | `/users` | List all users (paginated) | ADMIN only |
| GET | `/users/{id}` | Get user by ID | ADMIN or own user |
| PATCH | `/users/{id}` | Update user fields | ADMIN or own user |
| DELETE | `/users/{id}` | Delete user | ADMIN or own user |

---

## Example Requests

### Create a user

```bash
curl -i -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{
    "name": "John Doe",
    "email": "john@example.com",
    "password": "SecurePass123",
    "age": 25,
    "city": "New York"
  }'
```

### Login

```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "john@example.com",
    "password": "SecurePass123"
  }'
```

Response body:
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "user": {
    "id": 1,
    "name": "John Doe",
    "email": "john@example.com",
    "age": 25,
    "city": "New York",
    "role": "USER"
  }
}
```

The refresh token is returned as an `HttpOnly` cookie (`Set-Cookie: refresh_token=...`). It is scoped to `/auth` path only, so it is not sent on every request — only to auth endpoints.

### Authenticated request

```bash
curl -X GET http://localhost:8080/users/1 \
  -H "Authorization: Bearer <access_token>"
```

---

## Database Access (Local)

Connect via psql inside the container:

```bash
docker exec -it spring-boot-postgres psql -U postgres -d spring_dev
```

Inside psql:
```sql
\dt                        -- list tables
\d users                   -- describe users table
SELECT * FROM users;
SELECT * FROM flyway_schema_history;
\q                         -- quit
```

Connect via a GUI tool (DBeaver, TablePlus, DataGrip):
- **Host:** localhost
- **Port:** 5433
- **Database:** spring_dev
- **Username:** postgres
- **Password:** postgres

---

## Schema Migrations

Migrations live in `src/main/resources/db/migration/` and follow the naming convention `V{version}__{description}.sql`.

Current migrations:
- `V1__create_users_table.sql` — creates the `users` table
- `V2__create_refresh_token_table.sql` — creates the `refresh_tokens` table with a foreign key to `users`
- `V3__add_status_to_refresh_token.sql` — adds a status column to `refresh_tokens` (supports token rotation / reuse-detection)

**Rules:**
- Never edit a migration file after it has been applied to any environment. Flyway stores a checksum and will refuse to start if a file is changed.
- To change the schema, always add a new migration file (V3, V4, etc.).

---

## Environment Variables

| Variable | Description | Used by |
|----------|-------------|---------|
| `DB_HOST` | Database host | App startup |
| `DB_PORT` | Database port (5433 locally, 5432 in cloud) | App startup |
| `DB_NAME` | Database name (`spring_dev` locally; the managed DB name in cloud) | App startup |
| `DB_USER` | Database username | App startup |
| `DB_PASSWORD` | Database password | App startup |
| `DB_SSLMODE` | JDBC SSL mode — defaults to `disable` (local); set to `require` for the managed cloud DB | App startup |
| `JWT_SECRET_KEY` | Base64-encoded HMAC-SHA256 signing key | App startup + tests |

DB variables are not needed for tests — Testcontainers overrides the datasource. Only `JWT_SECRET_KEY` is required when running tests.

---

## Project Structure

```
src/
├── main/
│   ├── java/com/tl/spring_boot1/
│   │   ├── config/          — Spring Security filter chain, password encoder
│   │   ├── controller/      — REST endpoints (AuthController, UserController)
│   │   ├── dto/             — Request/response DTOs and records
│   │   ├── exception/       — Custom exceptions, GlobalExceptionHandler
│   │   ├── model/           — JPA entities (User, RefreshToken)
│   │   ├── repository/      — Spring Data JPA repositories
│   │   ├── security/        — JwtAuthenticationFilter
│   │   ├── service/         — Business logic (AuthService, UserService)
│   │   └── util/            — JwtUtil, RefreshTokenUtil
│   └── resources/
│       ├── application.properties
│       └── db/migration/    — Flyway SQL migration files
├── test/
│   ├── java/com/tl/spring_boot1/
│   │   ├── config/          — TestcontainersConfig (@TestConfiguration)
│   │   ├── controller/      — MockMvc slice tests (UserControllerTest, AuthControllerTest)
│   │   ├── service/         — Mockito unit tests (UserServiceTest, AuthServiceTest)
│   │   ├── util/            — util unit tests (JwtUtilTest, RefreshTokenUtilTest, ...)
│   │   ├── integrationTests/ — REST Assured + Testcontainers ITs (AuthIT, UserIT, BaseIntegrationTest)
│   │   ├── support/         — test-data builders & object mothers (UserBuilder, UserMother, ...)
│   │   └── SpringBoot1ApplicationTests.java
│   └── resources/
│       └── application.properties  — JWT config for tests (DB config commented out)
docker/
└── init-db.sql              — Creates spring_dev database on first container start
Dockerfile                   — Packages the app as a container image (non-root, JRE 21)
.dockerignore                — Excludes build/secret files from the Docker build context
.github/workflows/ci.yaml    — CI: build + test; publishes image to GHCR on merge to master
docker-compose.yml           — Local dev PostgreSQL container
.env.example                 — Environment variable template (committed, values commented)
.env.local                   — Your local values (gitignored, never committed)
run-local.sh                 — Loads .env.local and starts the app
run-tests.sh                 — Loads .env.local and runs tests
```

---

## Authorization

- **USER** (default role) — can read/update/delete own account only
- **ADMIN** — full access to all users

Access tokens expire in 1 hour. Refresh tokens expire in 7 days and are stored as a hashed value in the `refresh_tokens` table.

---

## Troubleshooting

**App fails to start with "connection refused" on port 5433**
The Docker container is not running. Run `docker compose up -d` first.

**App starts but `${DB_HOST}` is not resolved (literal string in logs)**
Environment variables were not exported before starting. Run `set -a; source .env.local; set +a` in the same terminal, then restart the app.

**Flyway error: "checksum mismatch for migration version X"**
A migration file that was already applied has been edited. Never edit applied migrations. If this happens in dev and you have no data worth keeping: `docker compose down`, `docker volume rm spring-boot1_postgres_data`, `docker compose up -d`, restart the app.

**Tests fail with "Failed to determine suitable driver class"**
`JWT_SECRET_KEY` or other env vars were not exported. Run `set -a; source .env.local; set +a` before running tests, or use `./run-tests.sh`.

**Port 5433 already in use**
Something else on your machine is using port 5433. Change the host port in `docker-compose.yml` and update `DB_PORT` in `.env.local` and `.env.example`.~~
