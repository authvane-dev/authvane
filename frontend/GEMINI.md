# Brehon Frontend Guidelines (Angular & Tailwind CSS)

## Tech Stack & Standards

- **Framework**: Angular 22+ using standalone components (`standalone: true`), modern Signals (`signal`, `computed`, `effect`), and `inject()` function dependency injection.
- **Styling**: Tailwind CSS with dark mode support.
- **Routing**: Lazy-loaded feature routes with functional route guards (`CanActivateFn`) and functional HTTP interceptors (`HttpInterceptorFn`).
- **Contract & API Generation**: `@openapitools/openapi-generator-cli` consuming `../contracts/openapi.json`.

---

## Language Policy

> [!IMPORTANT]
> **Strict English-Only**: All TypeScript files, HTML templates, CSS classes, comments, component names, variable names, routing paths, UI labels, and commit messages must be strictly in **English**. Do not use any other language anywhere in this module.

---

## Architecture & Code Conventions

1. **Never write manual API clients or DTO interfaces**:
   - Always run `npm run api:generate` to regenerate models and services from `contracts/openapi.json`.
   - Import services and models from `src/app/core/api`.
2. **Directory Structure**:
   - `src/app/core/api/`: Auto-generated OpenAPI TypeScript models and injectable services. Do NOT edit manually.
   - `src/app/core/guards/`: Authentication (`authGuard`) and role authorization (`roleGuard`) functional guards.
   - `src/app/core/interceptors/`: Bearer token injection and HTTP 401 automatic redirection (`authInterceptor`).
   - `src/app/features/auth/`: Sign-in, sign-up, and verification page components.
   - `src/app/features/admin/`: App Manager and Tenant Manager consoles.
   - `src/app/shared/`: Reusable presentational components, layouts, pipes, and directives.

---

## Build & Run Commands

- Generate API client: `npm run api:generate`
- Start development server: `npm start` (Runs on `http://localhost:4200`)
- Production build: `npm run build`
- Run tests: `npm test`
