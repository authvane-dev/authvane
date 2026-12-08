# Authvane Sample Service UI

A modern Angular management web application that consumes the `spring-boot-sample-service` API endpoints while executing user authentication (Login, Register, Refresh, and Logout) through the Authvane headless IAM service.

Built with:
- **Angular 22+** (Standalone Components, Signals, Functional Interceptors & Guards)
- **Spartan UI & Tailwind CSS** for a clean, developer-first, spartan interface design
- **Authvane Security & Connector Integration**

---

## Architecture Overview

```
+-----------------------------------+
|      Authvane Sample Service UI     |
|          (Angular 22)             |
+-----------------+-----------------+
                  |
         +--------+--------+
         |                 |
  (Auth Operations) (Business APIs)
         |                 |
         v                 v
+-----------------+ +------------------------------+
|    Authvane     | |  Spring Boot Sample Service  |
|  (:8080 / JWT)  | |     (:8081 / Resource)       |
+-----------------+ +------------------------------+
```

1. **Authentication Flow (Authvane)**:
   - **Register**: `POST /v1/{appSlug}/auth/register` (Registers tenant user under tenant slug).
   - **Login**: `POST /v1/{appSlug}/auth/token` with `grantType: "password"` (Returns RS256-signed JWT Access Token and single-use Refresh Token).
   - **Federated Sign-In**:
     - `GET /v1/{appSlug}/auth/providers?client_id=...` (Lists enabled identity providers for the application).
     - `GET /v1/{appSlug}/auth/federated/{providerAlias}/authorize` (Starts the OIDC Authorization Code + PKCE S256 redirect flow).
     - `POST /v1/{appSlug}/auth/token` with `grantType: "authorization_code"` (Redeems the short-lived callback code for Authvane tokens).
   - **Refresh**: `POST /v1/{appSlug}/auth/token` with `grantType: "refresh_token"` (Automatically refreshed by Angular HTTP Interceptor on 401 errors).
   - **Logout**: `POST /v1/{appSlug}/auth/logout` (Revokes the active refresh token, clears session state, and navigates to `providerLogoutUrl` if returned).

2. **Resource Consumption (Spring Boot Sample Service)**:
   - `GET /public/ping`: Public unauthenticated health check.
   - `GET /me`: Authenticated endpoint returning current principal (`AuthvanePrincipal`), assigned roles, and permissions.
   - `GET /reports/summary`: Aggregate invoice summary (requires `report:read`).
   - `GET /invoices`: Tenant-scoped invoice list (requires `invoice:read`).
   - `POST /invoices`: Create new invoice (requires `invoice:create`).
   - `POST /invoices/{id}/approve`: Approve invoice (requires `invoice:approve`, or `invoice:approve-large` if amount > 10,000).
   - `DELETE /invoices/{id}`: Delete invoice (requires `invoice:delete`).
   - `GET /invoices/export`: Export invoices as CSV (requires `invoice:export`).

---

## Configuration & Environment Variables

Environment variables can be inspected in `.env` / `.env.example` and configured in `src/environments/environment.ts`:

| Property | Default | Description |
|---|---|---|
| `authvaneBaseUrl` | `http://localhost:8080` | URL of the Authvane backend |
| `sampleServiceBaseUrl` | `http://localhost:8081` | URL of the Spring Boot Sample Service |
| `appSlug` | `acme` | Application slug registered in Authvane |
| `tenantSlug` | `acme-tenant` | Tenant slug under the application |
| `clientId` | `invoice-client` | Client ID configured for the application |

---

## Getting Started

### 1. Install Dependencies
```bash
npm install
```

### 2. Run the Development Server
```bash
npm start
```
The application will launch on `http://localhost:4201`.

### 3. Build for Production
```bash
npm run build
```

---

## Federated Sign-In Setup (Google OAuth)

To enable **Sign in with Google** in the Sample Service UI:

1. **Configure the Client in the Authvane Console**
   - Open your application -> **Clients**, edit the client matching `CLIENT_ID`, and ensure:
     - **Allowed origins** includes `http://localhost:4201`.
     - **Allowed redirect URIs** includes both:
       - `http://localhost:4201/auth/callback` (federated sign-in callback)
       - `http://localhost:4201/login` (post-logout redirect URI)

2. **Create a Google OAuth 2.0 Client**
   - In Google Cloud Console -> **APIs & Services -> Credentials**, create a **Web application** OAuth 2.0 Client ID.
   - Add the Authvane callback URL shown in the Authvane Console (for example, `http://localhost:8080/v1/{appSlug}/auth/federated/google/callback`) to Google's **Authorized redirect URIs**.

3. **Add the Identity Provider in Authvane**
   - Open **Identity providers** -> **Add provider** -> select the **Google** template.
   - Click **Load from discovery**, enter your Google Client ID and Client Secret, verify the `Enabled` switch is on, and save.
   - Ensure self-registration is enabled on the target tenant (`TENANT_SLUG`) if first-time federated users should be registered automatically.
