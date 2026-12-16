# Changelog

All notable changes to Authvane are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Docker Compose healthchecks for the backend and frontend services.

## [0.1.0] - 2026-12-15

### Added

- Headless, multi-tenant IAM server with Platform → App → Tenant hierarchy.
- OIDC discovery, ID tokens, and UserInfo endpoints.
- TOTP MFA with recovery codes for platform and app accounts.
- Federated sign-in with Google and any OIDC provider.
- RBAC with app-wide permission catalog and tenant-scoped roles.
- Multi-arch container images on GHCR with SBOM and provenance.

[Unreleased]: https://github.com/authvane-dev/authvane/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/authvane-dev/authvane/releases/tag/v0.1.0
