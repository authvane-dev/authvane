# Brehon (Brehon Identity & Access Management) - Project Guidelines

## Overview

This repository is a headless Identity & Access Management (IAM) monorepo consisting of:

- **`contracts/`**: Single source of truth for the OpenAPI schema (`openapi.json`).
- **`backend/`**: Headless REST API built with Spring Boot 4.1+, Java 21 LTS, Spring Security 7, Spring Data JPA, and Flyway.
- **`frontend/`**: Management console built with Angular 22+, standalone components, signals, and Tailwind CSS.
- **`docker/`**: Local infrastructure orchestrating PostgreSQL 16+ and Mailpit.

---

## CRITICAL: Language Policy

> [!IMPORTANT]
> **Strict English-Only Rule**: The entire codebase MUST be written exclusively in **English**.
>
> - All code, identifiers, classes, functions, variables, database tables, and column names must be in English.
> - All comments, docstrings, documentation, README files, commit messages, logs, and error messages must be in English.
> - **Any other non-English language is strictly forbidden** across the entire codebase.

---

## Monorepo Architecture & Contracts Workflow

Backend and frontend communicate via a **code-first contract cycle**:

1. Backend controllers and DTOs define the API endpoints.
2. `./mvnw clean verify` in `backend/` generates `contracts/openapi.json`.
3. `npm run api:generate` in `frontend/` reads `contracts/openapi.json` and generates TypeScript interfaces and Angular services into `frontend/src/app/core/api/`.
4. Hand-written API client code or duplicate DTO models in frontend are strictly prohibited.

---

## Core Infrastructure

- **Database**: PostgreSQL 16+ on `localhost:5432` (database: `brehon`, user: `brehon`, password: `brehon`). `citext` and `pgcrypto` extensions are required.
- **Mail Testing**: Mailpit on `localhost:1025` (SMTP) and `http://localhost:8025` (Web UI).
- **Backend API**: `http://localhost:8080` (Swagger UI at `/swagger-ui.html`).
- **Frontend Console**: `http://localhost:4200`.

---

## Security & Architecture Principles

- **Headless Architecture**: Brehon does not serve server-rendered HTML login pages or hold server-side session cookies. All clients interact via stateless REST APIs.
- **JWT & Keys**: Access tokens are short-lived JWTs. Each App property has dedicated asymmetric signing key pairs (RS256).
- **Token Rotation**: Refresh tokens are single-use with automatic reuse detection and revocation.
- **Password Security**: Argon2id hashing via Spring Security's `DelegatingPasswordEncoder`.
- **Database Migrations**: Flyway only. Manual DDL modifications outside Flyway migrations are not permitted.
