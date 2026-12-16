<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/authvane-lockup-on-dark.svg">
    <img src="docs/assets/authvane-lockup-on-light.svg" alt="Authvane" height="88">
  </picture>
</p>

<h3 align="center">Headless, multi-tenant identity and access management you host yourself.</h3>

<p align="center">
  <a href="https://github.com/authvane-dev/authvane/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/authvane-dev/authvane/ci.yml?branch=main&label=CI&style=flat-square" alt="CI status"></a>
  <a href="https://github.com/authvane-dev/authvane/releases"><img src="https://img.shields.io/github/v/release/authvane-dev/authvane?label=release&color=2563eb&style=flat-square" alt="Latest release"></a>
  <a href="https://github.com/orgs/authvane-dev/packages"><img src="https://img.shields.io/badge/images-ghcr.io-2563eb?style=flat-square&logo=docker&logoColor=white" alt="Container images on GHCR"></a>
  <a href="https://docs.authvane.dev"><img src="https://img.shields.io/badge/docs-docs.authvane.dev-2563eb?style=flat-square" alt="Documentation"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-1e40af?style=flat-square" alt="License: AGPL-3.0"></a>
</p>

<p align="center">
  <a href="https://docs.authvane.dev"><strong>Documentation</strong></a> ·
  <a href="#quick-start"><strong>Quick start</strong></a> ·
  <a href="https://docs.authvane.dev/self-hosting/overview"><strong>Self-hosting</strong></a> ·
  <a href="https://github.com/authvane-dev/authvane-examples"><strong>Examples</strong></a> ·
  <a href="CONTRIBUTING.md"><strong>Contributing</strong></a>
</p>

<br>

Authvane is an open-source IAM (Identity and Access Management) server for multi-tenant SaaS (Software as a Service) products. One Authvane server hosts many Apps; every App gets its own tenants, users, roles, permissions and signing keys, all managed from a built-in management console.

Authvane is **headless**: it never renders a login page or keeps a server-side session. Your frontend builds its own sign-in experience and talks to a stateless REST API, and your backend services verify the issued JWTs (JSON Web Tokens) offline.

> [!NOTE]
> Authvane is in its `0.x` self-hosted beta. It is ready to try and to run in your own infrastructure, but the API can still change between minor versions. Read the [release notes](https://github.com/authvane-dev/authvane/releases) before upgrading.

## How it works

```mermaid
sequenceDiagram
    autonumber
    participant UI as Your app UI
    participant AV as Authvane
    participant API as Your service

    UI->>AV: POST /v1/{appSlug}/auth/token
    AV-->>UI: Access token (JWT) + refresh token
    UI->>API: Authorization: Bearer <access token>
    API->>AV: JWKS public keys (cached)
    Note over API: Verify the token offline
    API->>AV: Effective permissions of the user
    API-->>UI: Protected resource
```

The hierarchy is **Platform → App → Tenant → Users & Roles**. App Managers run the platform from the console, Tenant Managers manage the users of their own tenant, and end users sign in through your app. Read [Concepts](https://docs.authvane.dev/getting-started/concepts) for the full model.

## Features

**Authentication**

- Email and password sign-up with email verification, password reset and user invitations.
- MFA (Multi-Factor Authentication) with TOTP (Time-based One-Time Password) apps and recovery codes, configurable per App as off, optional or required.
- Federated sign-in with Google or any OIDC (OpenID Connect) provider, completed by Authvane and returned to your UI as Authvane tokens.
- ID tokens, a userinfo endpoint and a per-App OIDC discovery document for the standard `openid`, `email` and `profile` scopes.
- Cloudflare Turnstile on sign-up, sign-in and password reset forms.

**Authorization**

- RBAC (Role-Based Access Control) with an App-wide permission catalog and tenant-scoped roles.
- Permissions declared in code by your services are registered automatically when they start.
- Role templates that are copied into every new tenant.
- A [Spring Boot connector](https://github.com/authvane-dev/authvane-connector-spring) that validates tokens and enforces `@AppPermission` on your endpoints.

**Multi-tenancy and isolation**

- Many Apps on one server, each with isolated tenants, users and clients.
- A dedicated RS256 signing key pair per App, with key rotation and a public JWKS (JSON Web Key Set).
- Tokens issued for one App are invalid in every other App.

**Security**

- Single-use refresh tokens with reuse detection that revokes the whole session chain.
- Argon2id password hashing and AES-256 encryption of signing keys at rest.
- Account lockout and per-recipient email throttling against brute-force and abuse.
- Audit events for security-relevant actions.

**Operations**

- Published Docker images for `linux/amd64` and `linux/arm64` on GHCR (GitHub Container Registry).
- PostgreSQL as the only dependency; SMTP (Simple Mail Transfer Protocol) is optional while you evaluate.
- Health checks, Prometheus metrics and structured logs out of the box.
- A responsive Angular management console for everything above.

## Quick start

Run Authvane on your machine with the published images. You need Docker with Docker Compose and `openssl`. No build and no email provider are required.

**1. Get the compose files**

```bash
git clone https://github.com/authvane-dev/authvane.git
cd authvane/docker
cp .env.prod.example .env.prod
```

**2. Set the required values in `.env.prod`** and leave everything else as it is:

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

**3. Start Authvane**

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod pull
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod up -d
```

**4. Create your App Manager account**

1. Open [http://localhost](http://localhost) and sign up.
2. Copy the verification link from the backend log, open it in your browser, then sign in:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod logs backend | grep actionUrl
   ```
3. Close public sign-up: set `AUTHVANE_PLATFORM_SIGNUP=closed` in `.env.prod` and run the `up -d` command again. Existing accounts and invitations keep working.

**5. Explore**

- Management console: [http://localhost](http://localhost)
- REST API: [http://localhost:8080](http://localhost:8080)
- Interactive API reference (Swagger UI): [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- Health and metrics: [http://localhost:8090/actuator/health](http://localhost:8090/actuator/health), bound to `127.0.0.1` only

To stop Authvane, run the same command with `down` instead of `up -d`. Add `-v` to also delete the database volume.

For a real deployment with TLS (Transport Layer Security), a reverse proxy, SMTP, Turnstile and backups, follow the [self-hosting guide](https://docs.authvane.dev/self-hosting/overview).

## Documentation

The documentation at [docs.authvane.dev](https://docs.authvane.dev) is available in English and Turkish.

- [Getting started](https://docs.authvane.dev/getting-started/quickstart): first App, first user, first token.
- [Authenticate users](https://docs.authvane.dev/authenticate-users/overview): sign-in, sessions, MFA, federated sign-in, ID tokens.
- [Protect your services](https://docs.authvane.dev/protect-your-services/overview): validating access tokens and checking permissions.
- [Self-hosting](https://docs.authvane.dev/self-hosting/overview): installation, configuration, email, observability and production checklist.
- API reference: every endpoint, generated from the OpenAPI contract.

The documentation sources live in [`docs/`](docs/).

## Ecosystem

- [`authvane-dev/authvane`](https://github.com/authvane-dev/authvane): the server, the management console, the OpenAPI contract, end-to-end tests, Docker setup and documentation (this repository).
- [`authvane-dev/authvane-connector-spring`](https://github.com/authvane-dev/authvane-connector-spring): Spring Boot starter that validates Authvane tokens and enforces endpoint permissions, published on Maven Central as `dev.authvane:authvane-connector-spring-boot-starter`.
- [`authvane-dev/authvane-examples`](https://github.com/authvane-dev/authvane-examples): sample applications, including a Spring Boot resource service, a sample UI and a Google sign-in UI.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for release notes and breaking changes.

## Contributing

Bug reports, documentation fixes and code contributions are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains the repository layout, the local development setup, the contract-driven workflow and the release process.

## Security

Please do not report vulnerabilities in public issues. Follow [SECURITY.md](SECURITY.md) to report them privately.

## License

Authvane is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0). The [Spring Boot connector](https://github.com/authvane-dev/authvane-connector-spring) is licensed under Apache-2.0 and the [examples](https://github.com/authvane-dev/authvane-examples) under MIT, so the code you embed in your own services is not covered by the AGPL.
