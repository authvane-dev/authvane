# Authvane Documentation

This directory contains the source code for the official Authvane documentation site, built with [Docusaurus 3](https://docusaurus.io/), `docusaurus-plugin-openapi-docs`, local offline search, and Mermaid diagram support.

## Requirements

- **Node.js**: v20+ or v22+ (tested with Node.js v24 LTS)
- **npm**: v10+

## Run locally

Install dependencies and start the local development server:

```bash
npm install
npm start
```

The documentation server starts at `http://localhost:3000`. Hot reloading is enabled for both Markdown/MDX content and configuration changes.

## Build

Compile the static website for production deployment:

```bash
npm run build
```

The output bundle is generated in the `build/` directory and is ready to be hosted by any static file server. The public site at https://docs.authvane.dev is deployed to Cloudflare Workers (static assets) with the configuration in `wrangler.jsonc`.

## Content structure

All documentation source files reside under the `content/` directory:

- `content/getting-started/`: High-level introduction, architecture concepts, and Docker Compose quickstart.
- `content/authenticate-users/`: Headless client authentication flows (sign-up, login, token refresh, password recovery, invitations).
- `content/protect-your-services/`: Backend integration guide, Spring Boot connector, offline JWT validation, and permission synchronization.
- `content/self-hosting/`: Deployment architecture, environment configuration, database maintenance, email delivery, and observability.
- `content/console/`: Guide for the Platform and Tenant management consoles.
- `content/reference/`: Complete technical reference for error codes, token claims, audit events, and API conventions.
- `content/api/`: Auto-generated OpenAPI reference documentation.

Document ordering within each sidebar section is governed by the `sidebar_position` metadata key in the file's frontmatter.

## API reference

The API reference documentation under `content/api/` is generated directly from the canonical OpenAPI specification at `../contracts/openapi.json`. 

- The `content/api/` directory is excluded from version control via `.gitignore`.
- Running `npm start`, `npm run build`, or `npm run typecheck` automatically executes `npm run gen-api`, ensuring API docs remain in sync with backend contract changes.
- When backend controllers or DTOs are updated, run `./mvnw clean verify` in `backend/` to regenerate `contracts/openapi.json`, then rebuild the documentation site (`npm run build`).

## Writing guidelines

Contributors must adhere to the following documentation standards:

1. **Strict English policy**: All documentation, comments, diagrams, and code snippets must be written exclusively in English.
2. **Headless focus**: Always emphasize that Authvane is headless and does not provide hosted login pages or server-side cookies.
3. **No placeholders**: Do not use TODO, TBD, "coming soon", or placeholder filler text.
4. **Link validation**: Use relative file paths (e.g. `../reference/tokens.mdx`) so broken links fail the build (`onBrokenLinks: 'throw'`).
5. **Exact configuration keys**: Use exact environment variable and property names matching `application.yml` and `AuthvaneProperties.java`.
