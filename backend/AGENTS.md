# AGENTS.md — Backend (Go + Docker)

Guidelines for AI coding agents working inside `backend/`.

## Scope & Ownership Boundary

- Own `backend/` and `.github/workflows/backend-ci.yml`.
- **DO NOT** modify files inside `frontend/` unless explicitly instructed by the user.
- Keep HTTP endpoints, JSON payloads, and error responses aligned with `../docs/api-contract.md` and `../documentation.md`. When contract changes are required, update `../docs/api-contract.md` in coordination with the frontend team.

## Architecture & Conventions

- **Language & Runtime**: Go `1.27.4` (version pinned in `backend/go.mod`).
- **HTTP Layer**: Prefer Go standard library `net/http` (`http.NewServeMux` with method/path patterns) and `log/slog` for structured JSON logging. Avoid adding external dependencies unless clearly justified.
- **API Contract**:
  - Public and admin endpoints live under `/api/v1`.
  - Healthcheck lives at `GET /health`.
  - All `4xx`/`5xx` responses must use the standard error envelope: `{"error":{"code":"...","message":"..."}}`.
  - All mutating endpoints (`POST`, `PUT`, `PATCH`, `DELETE`) require `Authorization: Bearer <token>`.
- **Layout**:
  - `cmd/server/` — process entrypoint, env config, graceful shutdown.
  - `internal/httpapi/` — HTTP handlers, routing, JSON response helpers.
- **Containers**: Multi-stage `Dockerfile` building a static binary into `gcr.io/distroless/static-debian13:nonroot`, using `/server -healthcheck` for container healthchecks.

## Verification Before Finishing

Run from `backend/`:

```bash
gofmt -l .
go vet ./...
go test -race ./...
golangci-lint run
docker build -t pkwmmap-backend:local .
```
