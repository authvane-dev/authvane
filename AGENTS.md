# AGENTS.md

Instructions for AI coding agents (Claude, Gemini, Codex, Cursor and others) working in this repository. Human contributors may find them useful too.

## Project

Authvane is a headless, multi-tenant identity and access management (IAM) server. This repository contains the server, the management console and the documentation site. The Spring Boot connector and the example applications live in separate repositories: `authvane-dev/authvane-connector-spring` and `authvane-dev/authvane-examples`.

## Repository layout

1. `backend/`: Spring Boot 4.1 API server, Java 21, PostgreSQL 16, Flyway. Package root: `dev.authvane.core`.
2. `frontend/`: Angular 22 management console.
3. `contracts/openapi.json`: the API contract, generated from the backend. Single source of truth for the console's API client.
4. `docker/`: Dockerfiles, compose files (`docker-compose.yml`, `.dev.yml`, `.prod.yml`) and example environment files.
5. `docs/`: Docusaurus documentation site. English pages in `docs/content/`, Turkish pages in `docs/i18n/tr/docusaurus-plugin-content-docs/current/`.
6. `e2e/`: Playwright end-to-end tests.
7. `.github/workflows/`: `ci.yml` (every pull request and push to `main`) and `release.yml` (`vX.Y.Z` tags publish the images to GHCR).

## Commands

1. Backend tests: `cd backend && ./mvnw -B test`
2. Focused backend tests: `cd backend && ./mvnw -B test -Dtest='<TestNames>'`
3. Backend formatting: `cd backend && ./mvnw spotless:apply`
4. Refresh the API contract: `cd backend && ./mvnw clean verify` (writes `contracts/openapi.json`)
5. Regenerate the console API client: `cd frontend && npm run api:generate`
6. Console tests and build: `cd frontend && npm test -- --watch=false && npm run build`
7. Documentation build (English and Turkish): `cd docs && npm ci && npm run build`
8. End-to-end tests (PostgreSQL and Mailpit running, see `CONTRIBUTING.md`): `cd e2e && npm run typecheck && npm test`
9. Local infrastructure: `cd docker && docker compose -f docker-compose.yml -f docker-compose.dev.yml --env-file .env.dev up -d postgres mailpit`

## Contract-driven cycle

1. Change backend controllers and DTOs.
2. Run `./mvnw clean verify` in `backend/` to refresh `contracts/openapi.json`.
3. Run `npm run api:generate` in `frontend/` to regenerate `frontend/src/app/core/api/`.
4. Never write HTTP services or DTO types by hand in the console, and never edit files under `frontend/src/app/core/api/`. That folder is generated and not committed.

## Backend conventions

1. Layers live under `dev.authvane.core`: `controller`, `dto`, `mapper`, `model`, `repository`, `service` (interfaces) and `service/impl` (implementations), `config`, `cli`.
2. Every service is an interface with an `...Impl` class. Use constructor injection with Lombok's `@RequiredArgsConstructor`.
3. Read time from the injected `Clock`, never from `Instant.now()` or similar. Tests use `MutableClock`.
4. Signal API errors with `ApiException` and a value from `ErrorCode`. Do not invent ad hoc status codes or response bodies.
5. No hard-coded tunables. Every duration, limit, URL or toggle is a property in `AuthvaneProperties`, validated at startup in `AuthvanePropertiesValidator`, bound from an environment variable in `application.yml` with a default where one makes sense, passed through `docker/docker-compose.yml` as `${VAR:-default}`, and listed in the `.env.*.example` files and in `backend/.env.example`.
6. Database changes go into a new Flyway migration `backend/src/main/resources/db/migration/V<n>__<description>.sql`. Never edit an existing migration.
7. Integration tests use `@IntegrationTest` (Testcontainers PostgreSQL). Put reusable test helpers in `src/test/java/dev/authvane/core/support/`.
8. Code is formatted by Spotless (Google Java Format, AOSP style). Run `./mvnw spotless:apply` before finishing.

## Console conventions

1. Standalone components, signals and `inject()`. Feature screens live under `src/app/features/platform/` and `src/app/features/tenant/`.
2. Build screens from the shared components in `src/app/shared/ui/`. Icons come from `@lucide/angular`.
3. Runtime configuration (`apiUrl`, Turnstile site key and feature flags) is read from `window.__env` through `src/environments/environment.ts`. In containers it is rendered by `docker/frontend-runtime-env.sh`; locally `frontend/public/env.js` is used.
4. Tests run on Vitest through the Angular unit-test builder.

## Documentation

1. When an English page in `docs/content/` changes, update its Turkish counterpart under `docs/i18n/tr/` in the same change. Do not translate commands, variable names, image names, error codes or UI strings.
2. Pages under `docs/content/api/` are generated from the contract. Do not edit them by hand.
3. New environment variables are documented in `docs/content/self-hosting/configuration.mdx`.

## Brand assets

1. `docs/assets/` is the single source of the Authvane brand: primary and mono marks, horizontal lockups, avatar, favicon, social preview, profile banner and brand sheet. `docs/assets/BRAND.md` lists every file with its purpose, the colour palette, the typography and the usage rules. Read it before any change that shows the logo, the product name as a wordmark or the brand colours.
2. Whenever a change needs a logo, icon, favicon, banner or social image (console screens, the documentation site, README files, email templates, error pages, release notes), use these files. Never draw a new logo, recreate it in code or CSS (Cascading Style Sheets), trace or redraw it, or use the legacy files `authvane-mark.svg`, `authvane-icon.svg` and `authvane-banner.svg`.
3. Choose the variant by context: `authvane-lockup-on-dark.svg` or `authvane-lockup-on-light.svg` for the logo with the name, `authvane-logo.svg` for the mark alone, `authvane-logo-mono-white.svg` or `authvane-logo-mono-dark.svg` where only one colour is possible, and `authvane-favicon.svg` (or its PNG (Portable Network Graphics) exports) below 24 px.
4. When an app needs an asset inside its own folder, copy the file from `docs/assets/` byte for byte; renaming it is fine. Existing copies: `frontend/public/brand/` and `frontend/public/favicon*` for the console, `docs/static/img/` for the documentation site, `public/brand/`, `public/favicon*` and `public/og/` in the `authvane-dev/website` repository for the marketing site, and `profile/assets/` in the `authvane-dev/.github` repository for the organization profile. Never edit a copy. If a file in `docs/assets/` changes, update every copy of it in the same change.
5. Use the brand colours by the hex values listed in `BRAND.md`. Do not introduce new brand blues or change the gradients.
6. Do not modify or regenerate the files in `docs/assets/` unless the task is about the brand itself; ask first.

## Language

Code, comments, log messages, error messages, commit messages and English documentation are written in English. Only the Turkish documentation under `docs/i18n/tr/` is written in Turkish.

## Security

1. Never commit `.env` files or real secrets, keys, tokens or passwords. Only `.env.example` and `.env.*.example` files are tracked, with placeholder values.
2. Never log secrets, tokens, Turnstile secrets or full email addresses. Mask personal data with `PiiMasking`.
3. Do not weaken authentication, authorization, tenant isolation or validation to make a test pass.

## Branching

1. Never push directly to `main`, under any circumstances.
2. Do all development on a branch created from `development`.
3. When the work is done, open a pull request (merge request) from that branch into `development`.

## Changelog

1. Every user-facing change adds a line under `## [Unreleased]` in `CHANGELOG.md`, in the matching `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed` or `Security` group.
2. Breaking changes start with `**Breaking:**`.
3. Internal-only changes (refactors, tests, CI, agent docs) do not get an entry.

## Working rules for agents

1. Before starting, update `development` and create a work branch from it: `git switch development`, `git pull`, then `git switch -c <type>/<short-description>`, where `<type>` is `feat`, `fix`, `docs`, `refactor`, `test` or `chore`.
2. Commit only on that work branch, with Conventional Commits messages (`feat: ...`, `fix: ...`, `docs: ...`).
3. Push only that work branch, then open a pull request from it into `development`. Never push to `main` or `development`, and never merge a pull request yourself; a human reviews and merges it.
4. Never run `git tag`, force-push, `git reset --hard`, or otherwise rewrite the history of a pushed branch.
5. Do not log in to registries or push images. Images are published only by `release.yml`.
6. Ask before adding a dependency, changing a public API contract in a breaking way, or editing CI workflows.
7. Before finishing, run the checks that cover your change: focused backend tests, then `./mvnw -B test`; console tests and build if the console changed; the documentation build if docs changed.
