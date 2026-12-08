# Authvane Google Login Demo UI

A minimal Angular 22 application styled with the same Spartan UI / Tailwind CSS design system as `sample-service-ui`. It authenticates users exclusively via **Sign in with Google** (federated OIDC + PKCE S256 through Authvane) and displays the decoded JWT access token header and claims in a table.

## Configuration

Copy `.env.example` to `.env` and fill in your Authvane application settings:

```bash
cp .env.example .env
```

| Variable | Description |
|---|---|
| `AUTHVANE_BASE_URL` | Base URL of your Authvane server (default `http://localhost:8080`) |
| `APP_SLUG` | Your Authvane application slug |
| `TENANT_SLUG` | Target tenant slug (must have self-registration enabled for first-time Google users) |
| `CLIENT_ID` | Public client ID configured in Authvane |

## Run Locally

```bash
npm install
npm start
```

The app runs on `http://localhost:4202`.

Make sure your Authvane **Public** client has:
- **Allowed origins:** `http://localhost:4202`
- **Allowed redirect URIs:**
  - `http://localhost:4202/auth/callback`
  - `http://localhost:4202/login`
