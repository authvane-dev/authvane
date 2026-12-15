<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/authvane-lockup-on-dark.svg">
    <img src="docs/assets/authvane-lockup-on-light.svg" alt="Authvane" height="72">
  </picture>
</p>

<p align="center">
  <strong>Headless Identity &amp; Access Management (IAM) Platform &amp; Management Console</strong>
</p>

<p align="center">
  <a href="#highlights">Highlights</a> •
  <a href="#tech-stack">Tech Stack</a> •
  <a href="#monorepo-architecture">Architecture</a> •
  <a href="#quick-start">Quick Start</a> •
  <a href="#contract-driven-cycle">Contracts</a> •
  <a href="#documentation">Docs</a>
</p>

---

Authvane is a modern, developer-first, headless IAM solution designed for multi-tenant, distributed SaaS architectures. It decouples identity workflows, authorization rules, and cryptographic token issuance from application layers while providing a modern management console.

---

## Highlights

- **Headless & Stateless**: Clean, RESTful APIs without server-side session cookies or server-rendered login templates.
- **Asymmetric Signing & Multi-App Isolation**: Dedicated RS256 signing key pairs per App property with automatic key rotation.
- **Refresh Token Rotation**: Single-use refresh tokens backed by automatic reuse detection and instantaneous cascade revocation.
- **Strict Security Primitives**: Argon2id password hashing via Spring Security, AES-256 key encryption at rest, account lockout, per-recipient email throttling and Cloudflare Turnstile support.
- **Contract-Driven Monorepo**: Code-first OpenAPI schema generation guarantees 100% type synchronization between backend and frontend.
- **Complete Docker Orchestration**: One-command local setup powering PostgreSQL, Mailpit, Backend API, and Frontend Console.

---

## Tech Stack

| Domain | Technologies |
| :--- | :--- |
| **Backend** | Java 21 LTS, Spring Boot 4.1+, Spring Security 7, Spring Data JPA, Flyway, PostgreSQL 16+ |
| **Frontend** | Angular 22+, Standalone Components, Angular Signals, Tailwind CSS, Lucide Icons, Nginx |
| **Contracts** | OpenAPI 3.0 (`openapi.json`), OpenAPI Generator CLI |
| **Infrastructure** | Docker, Docker Compose, Mailpit (Local SMTP) |

---

## Monorepo Architecture

```text
authvane/
├── contracts/                        # Single source of truth for the API contract
│   └── openapi.json                  # Generated from backend, consumed by frontend
│
├── backend/                          # Headless REST API (Spring Boot 4.1+)
│   ├── src/main/java/                # Core controllers, services, security, and models
│   ├── src/main/resources/           # Configuration and Flyway migrations (db/migration/)
│   └── pom.xml                       # Maven build configuration
│
├── frontend/                         # Management Console (Angular 22+)
│   ├── src/app/core/api/             # [GENERATED] Strongly-typed OpenAPI TypeScript clients
│   ├── src/app/features/             # Platform admin & Tenant management modules
│   └── package.json                  # Node dependencies and build scripts
│
├── e2e/                              # Playwright end-to-end tests (separate npm project)
│   ├── playwright.config.ts          # Starts backend and console if they are not running
│   ├── support/                      # API client, Mailpit client, scenario builders, browser helpers
│   └── tests/                        # One spec file per area; each test starts with its scenario ID
│
└── docker/                           # Production-ready containerization setup
    ├── docker-compose.yml            # Shared base for all environments
    ├── docker-compose.dev.yml        # Development overrides (Mailpit, exposed ports)
    ├── docker-compose.prod.yml       # Production overrides (strict requirements, hardened ports)
    ├── .env.dev.example              # Development environment template
    ├── .env.prod.example             # Production environment template
    ├── backend.Dockerfile            # Multi-stage Java 21 build
    ├── frontend.Dockerfile           # Multi-stage Angular 22 + Nginx build
    ├── frontend-runtime-env.sh       # Runtime configuration entrypoint hook
    └── nginx/default.conf            # Static files & SPA routing rules
```

### Related repositories

- [`authvane-dev/authvane`](https://github.com/authvane-dev/authvane) — Core Authvane server, Management Console, OpenAPI contracts, E2E tests, Docker setup, and documentation (this repository).
- [`authvane-dev/authvane-connector-spring`](https://github.com/authvane-dev/authvane-connector-spring) — Spring Boot starter library for validating Authvane tokens and enforcing endpoint permissions.
- [`authvane-dev/authvane-examples`](https://github.com/authvane-dev/authvane-examples) — Sample applications (`spring-boot-sample-service`, `sample-service-ui`, and `google-login-ui`).

---

## Quick Start

Run Authvane on your machine with the published images. No build and no email provider are needed. You need Docker with Docker Compose and `openssl`.

### 1. Get the compose files

```bash
git clone https://github.com/authvane-dev/authvane.git
cd authvane/docker
cp .env.prod.example .env.prod
```

### 2. Set the required values

Open `.env.prod` and set these values. Leave everything else as it is.

```bash
AUTHVANE_VERSION=0.1.0
FRONTEND_API_URL=http://localhost:8080
AUTHVANE_PUBLIC_BASE_URL=http://localhost:8080
AUTHVANE_CONSOLE_ORIGIN=http://localhost
AUTHVANE_TRUSTED_PROXIES=127.0.0.1
POSTGRES_PASSWORD=<any long random value>
AUTHVANE_KEY_ENCRYPTION_KEY=<output of: openssl rand -base64 32>
```

`SPRING_MAIL_HOST` is empty by default. Without an SMTP server, Authvane writes the links of App Manager emails (verification, password reset, invitations) to the backend log.

### 3. Start Authvane

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod pull
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod up -d
```

### 4. Create your App Manager account

1. Open [http://localhost](http://localhost) and sign up.
2. Copy the verification link from the backend log, open it in your browser, then sign in:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod logs backend | grep actionUrl
   ```
3. Close public sign-up: set `AUTHVANE_PLATFORM_SIGNUP=closed` in `.env.prod` and run the `up -d` command again. Existing accounts and invitations keep working.

### 5. Access services

| Service | URL | Description |
| :--- | :--- | :--- |
| **Management Console** | [http://localhost](http://localhost) | Angular management UI |
| **Backend REST API** | [http://localhost:8080](http://localhost:8080) | Headless API root |
| **Swagger UI** | [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) | Interactive API explorer |
| **Actuator & Metrics** | [http://localhost:8090/actuator/health](http://localhost:8090/actuator/health) | Health checks and Prometheus metrics (bound to `127.0.0.1`) |

To stop Authvane, run the same command with `down` instead of `up -d`. Add `-v` to also delete the database volume.

For a real deployment (TLS, reverse proxy, SMTP, Turnstile, backups), follow the [self-hosting guide](https://docs.authvane.dev/self-hosting/overview).

---

## Documentation

The full documentation is available at [docs.authvane.dev](https://docs.authvane.dev), in English and Turkish. It covers self-hosting, authenticating users, protecting your services, the management console and the API reference. The sources live in [`docs/`](docs/).

---

## Local Development Workflow

If you are developing components locally, follow this step-by-step workflow:

### Prerequisites
- **Java 21 LTS** (`java -version`)
- **Node.js 22+** & **npm 11+**
- **Docker & Docker Compose**

### Step 1: Start Supporting Infrastructure
Run PostgreSQL and Mailpit in the background:
```bash
cd docker
docker compose -f docker-compose.yml -f docker-compose.dev.yml --env-file .env.dev up -d postgres mailpit
```

### Step 2: Run Backend & Generate Contracts
1. Navigate to the backend directory:
   ```bash
   cd ../backend
   cp .env.example .env
   ```
2. Run database migrations and verify the API schema:
   ```bash
   ./mvnw clean verify
   ```
   > **Note**: This automatically generates and updates the single source of truth at `contracts/openapi.json`.
3. Start the Spring Boot application:
   ```bash
   ./mvnw spring-boot:run
   ```

### Step 3: Generate API Clients & Start Frontend
1. Navigate to the frontend directory:
   ```bash
   cd ../frontend
   npm install
   ```
2. Generate TypeScript models and services from `contracts/openapi.json`:
   ```bash
   npm run api:generate
   ```
3. Start the Angular development server:
   ```bash
   npm start
   ```
   Open [http://localhost:4200](http://localhost:4200) in your browser.

### Step 4: Run End-to-End Tests
```bash
cd docker
docker compose -f docker-compose.yml -f docker-compose.dev.yml --env-file .env.dev up -d
cd ../e2e
npm install
npx playwright install chromium
npm test
```
- PostgreSQL and Mailpit must be running. Playwright starts the backend and the console when they are not already running.
- Before every run, data from previous E2E runs (`@e2e.test` accounts and their applications) is deleted. Data created during manual testing is not touched.
- Each test name starts with the ID of its scenario in the manual test list (for example `PLAT-01`).
- Useful commands: `npm run test:headed`, `npm run test:ui`, `npm run report`, `npx playwright test tests/<file>.spec.ts`.

---

## Contract-Driven Cycle

Handwritten HTTP services and manual DTO mapping in the frontend are strictly prohibited. The repository follows a deterministic cycle:

```
[ Backend Controllers / DTOs ]
            │
            ▼ (./mvnw clean verify)
[ contracts/openapi.json ]
            │
            ▼ (npm run api:generate)
[ frontend/src/app/core/api/ ]
```

When API endpoints or payload definitions change:
1. Update backend DTOs and Controller methods.
2. Run `./mvnw clean verify` in `backend/` to refresh `contracts/openapi.json`.
3. Run `npm run api:generate` in `frontend/` to generate updated TypeScript interfaces and services.

---

## Security & Architectural Principles

- **Strict Language Policy**: The entire codebase, documentation, logs, error messages, and commits are strictly English-only.
- **Zero In-Memory Plaintext Secrets**: Cryptographic key pairs and sensitive tokens are encrypted using AES-256 before persisting to PostgreSQL.
- **Stateless Authentication**: Access tokens are stateless RS256 JWTs verified via public keys.
- **Automated Database Evolutions**: All DDL and DML changes are versioned via Flyway migrations located under `backend/src/main/resources/db/migration/`.

---

## Releasing

- The backend and management console are released together under a single product version.
- The Maven version in `backend/pom.xml` always remains on the next `-SNAPSHOT` version; the release version is injected at image build time via `APP_VERSION`.
- Every pull request and push to `main` runs `.github/workflows/ci.yml` (backend tests, console tests, documentation build, and `linux/amd64` image builds).
- Pushing a `vX.Y.Z` Git tag on `main` triggers `.github/workflows/release.yml`, which runs the CI workflow as a gate and then publishes `ghcr.io/authvane-dev/authvane-backend` and `ghcr.io/authvane-dev/authvane-frontend` for `linux/amd64` and `linux/arm64`.
- The Spring Boot connector is released independently from its own repository ([`authvane-dev/authvane-connector-spring`](https://github.com/authvane-dev/authvane-connector-spring)).

---

## License

Authvane is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0). The [Spring Boot connector](https://github.com/authvane-dev/authvane-connector-spring) is licensed under Apache-2.0 and the [examples](https://github.com/authvane-dev/authvane-examples) under MIT, so the code you embed in your own services is not covered by the AGPL.
