# Contributing to Authvane

Thank you for your interest in Authvane. Bug reports, documentation fixes and code contributions are all welcome.

## Before you start

1. **Security issues:** Do not open a public issue. Follow [SECURITY.md](SECURITY.md).
2. **Bugs and feature ideas:** Open an issue with the matching template first. For anything larger than a small fix, wait for a maintainer to confirm the direction before you write code, so your work is not wasted.
3. **Questions about using Authvane:** Check the [documentation](https://docs.authvane.dev) first.

## Development setup

The conventions of this repository (layout, commands, coding rules, security rules) are described in [AGENTS.md](AGENTS.md). The file is written for AI coding agents, but it is the shortest complete guide for human contributors too.

## Repository layout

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

## Local development setup

You need Java 21, Node.js 22 and Docker with Docker Compose. Follow these steps in order.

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

## Contract-driven cycle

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

## Engineering principles

- **Strict Language Policy**: The entire codebase, documentation, logs, error messages, and commits are strictly English-only.
- **Zero In-Memory Plaintext Secrets**: Cryptographic key pairs and sensitive tokens are encrypted using AES-256 before persisting to PostgreSQL.
- **Stateless Authentication**: Access tokens are stateless RS256 JWTs verified via public keys.
- **Automated Database Evolutions**: All DDL and DML changes are versioned via Flyway migrations located under `backend/src/main/resources/db/migration/`.

## Making a change

1. Fork the repository and create a branch from `main`.
2. Keep the change focused on one topic. Separate refactorings from behavior changes.
3. If you change the API, follow the contract-driven cycle: update the backend, run `./mvnw clean verify` in `backend/` to refresh `contracts/openapi.json`, then run `npm run api:generate` in `frontend/`. Commit the updated contract.
4. Add or update tests for every behavior change.
5. Update the documentation in `docs/content/` when you change behavior, configuration or the API. If you cannot write the Turkish version under `docs/i18n/tr/`, say so in the pull request and a maintainer will update it.
6. Run the checks before you open the pull request:
   ```bash
   (cd backend && ./mvnw spotless:apply && ./mvnw -B test)
   (cd frontend && npm test -- --watch=false && npm run build)
   (cd docs && npm run build)
   ```

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/): `<type>(<optional scope>): <summary>`.

1. Types: `feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `ci`.
2. Common scopes: `backend`, `frontend`, `docker`, `db`, `config`, `e2e`, `i18n`.
3. Example: `fix(backend): reject expired invitation tokens with invitation_expired`.

## Pull requests

1. Fill in the pull request template and link the related issue.
2. The CI workflow must be green. It runs the backend tests, the console tests, the documentation build and the image builds.
3. A maintainer reviews every pull request. Expect questions and change requests; they are part of keeping an identity server safe.
4. Never include real secrets, tokens or personal data in code, tests, logs or screenshots.

## Release process

- The backend and management console are released together under a single product version.
- The Maven version in `backend/pom.xml` always remains on the next `-SNAPSHOT` version; the release version is injected at image build time via `APP_VERSION`.
- Every pull request and push to `main` runs `.github/workflows/ci.yml` (backend tests, console tests, documentation build, and `linux/amd64` image builds).
- Before opening the `development` → `main` release pull request, prepare `CHANGELOG.md` on a branch created from `development`: move the entries under `## [Unreleased]` into a new `## [X.Y.Z] - YYYY-MM-DD` section (leaving `## [Unreleased]` empty), update the comparison links at the bottom of the file so `[Unreleased]` points to `vX.Y.Z...HEAD` and add the `[X.Y.Z]` release tag link, and merge that branch into `development` via pull request. Then open and merge the `development` → `main` pull request before pushing the `vX.Y.Z` tag.
- Pushing a `vX.Y.Z` Git tag on `main` triggers `.github/workflows/release.yml`, which runs the CI workflow as a gate and then publishes `ghcr.io/authvane-dev/authvane-backend` and `ghcr.io/authvane-dev/authvane-frontend` for `linux/amd64` and `linux/arm64`.
- The Spring Boot connector is released independently from its own repository ([`authvane-dev/authvane-connector-spring`](https://github.com/authvane-dev/authvane-connector-spring)).

## AI-assisted contributions

AI coding tools are welcome. [AGENTS.md](AGENTS.md), `CLAUDE.md` and `.gemini/settings.json` load the project rules into the common tools. You are responsible for every line you submit: review and test it as if you had written it yourself.

## License

Authvane is licensed under the [GNU Affero General Public License v3.0](LICENSE). By submitting a contribution, you agree that it is licensed under the same license.
