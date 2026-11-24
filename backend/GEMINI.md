# Brehon Backend Guidelines (Spring Boot & Java 21)

## Tech Stack & Standards

- **Java**: Java 21 LTS (prefer records for DTOs, modern pattern matching, immutable collections).
- **Framework**: Spring Boot 4.1.2, Spring Security 7, Spring Data JPA.
- **API Documentation**: Springdoc OpenAPI 3.2.0 (`/v3/api-docs`, `/swagger-ui.html`).
- **Database & Migrations**: PostgreSQL 16+, Flyway (`src/main/resources/db/migration/`).
- **Cryptography**: Argon2id password hashing via `DelegatingPasswordEncoder`, Nimbus JOSE + JWT.
- **Rate Limiting**: JVM-level token bucket (Bucket4j + Caffeine).

---

## Language Policy

> [!IMPORTANT]
> **Strict English-Only**: All Java code, packages, class names, method names, variable names, SQL migrations, YAML files, log messages, exception messages, and comments must be strictly in **English**. Do not use any other language anywhere in this module.

---

## Directory Structure & Responsibilities

- `com.brehon.core.config`: Security, CORS, OpenAPI, auditing, and mail beans.
- `com.brehon.core.controller`: REST controllers. Every endpoint must declare OpenAPI annotations (`@Operation`, `@Tag`, `@ApiResponse`).
- `com.brehon.core.service`: Business logic and transaction boundaries (`@Transactional`). `AuthenticationService` owns login, token issuing, and revocation.
- `com.brehon.core.repository`: Spring Data JPA repositories.
- `com.brehon.core.model`: Entities extending `BaseAuditableEntity` where appropriate.
- `com.brehon.core.dto`: Immutable Java records for request and response payloads.
- `src/main/resources/db/migration`: Flyway versioned migration scripts (`V1__initial_schema.sql`, etc.).

---

## Build & Test Commands

- Compile: `./mvnw clean compile`
- Run Unit & Slice Tests: `./mvnw test`
- Generate OpenAPI Schema Contract: `./mvnw clean verify` (Requires running PostgreSQL, outputs to `../contracts/openapi.json`)
- Run Service: `./mvnw spring-boot:run`
