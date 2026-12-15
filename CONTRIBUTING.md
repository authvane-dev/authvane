# Contributing to Authvane

Thank you for your interest in Authvane. Bug reports, documentation fixes and code contributions are all welcome.

## Before you start

1. **Security issues:** Do not open a public issue. Follow [SECURITY.md](SECURITY.md).
2. **Bugs and feature ideas:** Open an issue with the matching template first. For anything larger than a small fix, wait for a maintainer to confirm the direction before you write code, so your work is not wasted.
3. **Questions about using Authvane:** Check the [documentation](https://docs.authvane.dev) first.

## Development setup

Follow the "Local Development Workflow" section of the [README](README.md). In short, you need Java 21, Node.js 22 and Docker with Docker Compose.

The conventions of this repository (layout, commands, coding rules, security rules) are described in [AGENTS.md](AGENTS.md). The file is written for AI coding agents, but it is the shortest complete guide for human contributors too.

## Making a change

1. Fork the repository and create a branch from `main`.
2. Keep the change focused on one topic. Separate refactorings from behavior changes.
3. If you change the API, follow the contract-driven cycle: update the backend, run `./mvnw clean verify` in `backend/` to refresh `contracts/openapi.json`, then run `npm run api:generate` in `frontend/`. Commit the updated contract.
4. Add or update tests for every behavior change.
5. Update the documentation in `docs/content/` when you change behavior, configuration or the API. If you cannot write the Turkish version under `docs/i18n/tr/`, say so in the pull request and a maintainer will update it.
6. Run the checks before you open the pull request:
   ```bash
   (cd backend && ./mvnw spotless:apply && ./mvnw -B test)
   (cd frontend && npm test -- --watch=false && npm run build)
   (cd docs && npm run build)
   ```

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/): `<type>(<optional scope>): <summary>`.

1. Types: `feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `ci`.
2. Common scopes: `backend`, `frontend`, `docker`, `db`, `config`, `e2e`, `i18n`.
3. Example: `fix(backend): reject expired invitation tokens with invitation_expired`.

## Pull requests

1. Fill in the pull request template and link the related issue.
2. The CI workflow must be green. It runs the backend tests, the console tests, the documentation build and the image builds.
3. A maintainer reviews every pull request. Expect questions and change requests; they are part of keeping an identity server safe.
4. Never include real secrets, tokens or personal data in code, tests, logs or screenshots.

## AI-assisted contributions

AI coding tools are welcome. [AGENTS.md](AGENTS.md), `CLAUDE.md` and `.gemini/settings.json` load the project rules into the common tools. You are responsible for every line you submit: review and test it as if you had written it yourself.

## License

Authvane is licensed under the [GNU Affero General Public License v3.0](LICENSE). By submitting a contribution, you agree that it is licensed under the same license.
