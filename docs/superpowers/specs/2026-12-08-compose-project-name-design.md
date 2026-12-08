# Design: unique Compose project names per checkout

Date: 2026-12-08
Status: awaiting approval

## Intent

Running `docker compose up` in a second checkout (worktree or main checkout) currently joins the
same Compose project as the first: `docker-compose/docker-compose.yml` declares no `name:`, so
Compose derives `docker-compose` from the directory name, which is identical everywhere. The
collision makes `docker compose ls` report one project spanning two config-file paths, lets two
checkouts share the project-prefixed volumes (`docker-compose_keycloak-data`, the Postgres data
volumes), and produced the confusing runtime state investigated on 2026-12-08 where a healthy
gateway container had no host port published.

## Goals

- Each checkout's docker-compose stack gets its own Compose project name, and therefore its own
  named volumes.
- Forgetting the setup step fails loudly instead of silently colliding.

## Non-goals

- Per-app compose files (`gateway/src/main/docker/*.yml` etc., which declare static `name:`
  values). They are generator-owned and out of scope for this change.
- Migrating or renaming existing `docker-compose_*` volumes.
- CI workflow changes; there are no compose-invoking workflows in `.github/`.

## Anti-goals

- A static `name:` value: it renames the project but still collides across checkouts.
- Any solution that needs manual `-p` on every command.

## Approaches considered

- **A. Per-worktree `.env` with fail-fast interpolation (chosen).** Compose-native, no new
  tooling, no script changes: `.env` is auto-loaded from the project directory (the directory of
  the first `-f` file). The cost is one copy step per checkout; the fail-fast message makes a
  missed step obvious.
- **B. Auto-derived name via a Node wrapper.** Zero discipline, but adds a script, only covers
  npm scripts, and does nothing for the README's raw `docker compose` usage.
- **C. Static `name:`.** Rejected: does not solve the collision.

## Design

1. `docker-compose/docker-compose.yml`: add a top-level
   `name: ${COMPOSE_PROJECT_NAME:?copy docker-compose/.env.example to docker-compose/.env and set a unique name}`
   before `services:`.
2. `docker-compose/.env.example` (new, committed): documents the variable and shows example
   values, e.g. `myportfolio-main` for the main checkout and `myportfolio-<worktree-name>` for a
   worktree. It contains a commented-out placeholder value, not a working default, so a copied
   file must be edited (or the fail-fast message fires).
3. `.gitignore`: add `docker-compose/.env` (the file is per-checkout and must not be committed).
4. `docker-compose/README-DOCKER-COMPOSE.md`: add a short "Before you start" step (copy
   `.env.example` to `.env`, set a unique name), state that volume names are now prefixed with
   the project name, and keep the existing "run one stack at a time" note (host ports 9080/9443
   are still shared).
5. No `package.json` changes: `docker compose -f docker-compose/docker-compose.yml ...` from the
   repo root loads `docker-compose/.env` because the project directory is the first `-f` file's
   directory. Shell-exported `COMPOSE_PROJECT_NAME` still takes precedence, so CI can set it
   directly instead of creating the file.

## Consequences

- Existing volumes named `docker-compose_*` are no longer attached; the new project creates fresh
  volumes. Keycloak re-imports the realm from `./realm-config` (on `V:` this depends on the Dev
  Drive bind-mount workaround documented in the README).
- Anyone who already ran the stack must create `docker-compose/.env` once before the next `up`.
- `docker compose ls` should show one project per checkout, each with a single config file.

## Verification

- `docker compose -f docker-compose/docker-compose.yml config --environment` shows the configured
  `COMPOSE_PROJECT_NAME`.
- Without `docker-compose/.env`, the same command fails with the custom message.
- `docker compose -f docker-compose/docker-compose.yml up -d` then `docker compose ls` shows the
  unique project name and only the worktree config file.
