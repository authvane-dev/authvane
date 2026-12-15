# Security Policy

Authvane is an identity and access management server, so we take security reports seriously and appreciate responsible disclosure.

## Supported versions

Authvane is in its `0.x` series. Security fixes are released for the latest published version only. Upgrade to the latest release before reporting an issue you found on an older version.

## Reporting a vulnerability

Please do not report security vulnerabilities through public GitHub issues, discussions or pull requests.

Report them privately through GitHub instead:

1. Open [Report a vulnerability](https://github.com/authvane-dev/authvane/security/advisories/new) in this repository.
2. Describe the issue, the affected version or commit, and the steps to reproduce it. A proof of concept, the impact you expect and any suggested fix help us respond faster.
3. Do not include real user data, tokens or secrets from a production system in the report.

If you cannot use GitHub's form, email [security@authvane.dev](mailto:security@authvane.dev) with the same information instead.

## What to expect

1. We acknowledge your report within 5 business days.
2. We send an initial assessment, including whether we accept the issue as a vulnerability, within 10 business days.
3. We keep you informed while we work on a fix, and we agree on a disclosure date with you. We aim to release a fix within 90 days of the report.
4. Once the fix is released, we publish a GitHub security advisory and credit you, unless you prefer to stay anonymous.

## Scope

In scope:

1. The Authvane server (`backend/`), the management console (`frontend/`) and the published container images `ghcr.io/authvane-dev/authvane-backend` and `ghcr.io/authvane-dev/authvane-frontend`.
2. The default configuration shipped in `docker/`.

Out of scope:

1. Deployments that ignore the [production guidance](https://docs.authvane.dev/self-hosting/running-in-production), for example running without TLS, with the sample secrets from the `.env.*.example` files, or with an exposed actuator port.
2. Volumetric denial of service and missing IP-based rate limiting. Authvane expects a reverse proxy or API gateway to enforce rate limits, as described in the production guidance.
3. Vulnerabilities in third-party dependencies without a demonstrated impact on Authvane. Please report those to the upstream project.

The Spring Boot connector and the example applications have their own repositories: [authvane-connector-spring](https://github.com/authvane-dev/authvane-connector-spring) and [authvane-examples](https://github.com/authvane-dev/authvane-examples). Report issues in the connector through its repository.
