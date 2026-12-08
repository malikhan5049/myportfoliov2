# Unique Compose Project Names Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give each checkout (main checkout or worktree) its own Compose project name for the `docker-compose/docker-compose.yml` stack, so containers and named volumes never collide across checkouts.

**Architecture:** A top-level `name:` on the compose file interpolates a required `COMPOSE_PROJECT_NAME` from a per-checkout, gitignored `docker-compose/.env`. Compose loads that file automatically because the project directory is the first `-f` file's directory. A committed `.env.example` documents the required value; an unset or empty value aborts with a custom message.

**Tech Stack:** Docker Compose v2 (file format, interpolation), Git, Markdown docs.

**Spec:** `docs/superpowers/specs/2026-12-08-compose-project-name-design.md`

## Global Constraints

- Scope is `docker-compose/docker-compose.yml` only. Do not touch `gateway|blog|store|orders|payments/src/main/docker/*.yml`.
- Do not rename or delete existing `docker-compose_*` volumes.
- No `package.json` or CI changes.
- The required variable is `COMPOSE_PROJECT_NAME`; the fail-fast message must not contain a colon.
- `docker-compose/.env` is per-checkout and must never be committed.

## Review Focus

- `docker compose` invoked from the repo root (`-f docker-compose/docker-compose.yml`) and from inside `docker-compose/` must both pick up `docker-compose/.env`.
- A shell-exported `COMPOSE_PROJECT_NAME` must override the `.env` file (CI path).
- A copied-but-unedited `.env` (empty value) must still fail fast, not silently use the directory default.
- `docker-compose/.env` must be ignored by Git while `.env.example` is tracked.
- Existing `docker-compose_*` volumes must be left untouched (no `down -v` in any step).

---

### Task 1: Fail-fast project name, example env, and gitignore

**Files:**
- Modify: `docker-compose/docker-compose.yml:1` (insert before `services:`)
- Create: `docker-compose/.env.example`
- Modify: `.gitignore` (append a new section at end)

**Interfaces:**
- Consumes: nothing.
- Produces: the interpolation variable `COMPOSE_PROJECT_NAME`, required by every `docker compose` invocation that reads `docker-compose/docker-compose.yml`.

- [ ] **Step 1: Confirm the bug before changing anything**

Run from the repo root:
```powershell
docker compose -f docker-compose/docker-compose.yml config --format json | Select-String '"name"'
```
Expected: output containing `"name": "docker-compose"` — the directory-derived name that every checkout shares.

- [ ] **Step 2: Add the required project name to the compose file**

Insert as the new first line of `docker-compose/docker-compose.yml`, before `services:`:
```yaml
name: "${COMPOSE_PROJECT_NAME:?copy docker-compose/.env.example to docker-compose/.env and set a unique name}"
```

- [ ] **Step 3: Create `docker-compose/.env.example`**

Exact content:
```dotenv
# Unique Compose project name for THIS checkout. Copy this file to .env in the
# same directory and replace the empty value below:
#   main checkout:  myportfolio-main
#   a worktree:     myportfolio-<worktree-name>
# Every checkout needs a different name; named volumes are prefixed with it.
COMPOSE_PROJECT_NAME=
```

- [ ] **Step 4: Verify the fail-fast behavior**

Run from the repo root with no env file and no shell variable:
```powershell
docker compose -f docker-compose/docker-compose.yml config --format json
```
Expected: non-zero exit and an error containing `copy docker-compose/.env.example to docker-compose/.env and set a unique name`.

- [ ] **Step 5: Verify the success path via the env file**

```powershell
Copy-Item docker-compose/.env.example docker-compose/.env
(Get-Content docker-compose/.env) -replace '^COMPOSE_PROJECT_NAME=$','COMPOSE_PROJECT_NAME=myportfolio-plan-test' | Set-Content docker-compose/.env
docker compose -f docker-compose/docker-compose.yml config --format json | Select-String '"name"'
docker compose -f docker-compose/docker-compose.yml config --environment | Select-String 'COMPOSE_PROJECT_NAME'
```
Expected: `"name": "myportfolio-plan-test"` and `COMPOSE_PROJECT_NAME=myportfolio-plan-test`.

- [ ] **Step 6: Verify the same file is loaded from inside `docker-compose/`**

```powershell
Push-Location docker-compose
docker compose config --format json | Select-String '"name"'
Pop-Location
```
Expected: `"name": "myportfolio-plan-test"` (project directory is the compose file's directory).

- [ ] **Step 7: Verify a shell variable overrides the file**

```powershell
$env:COMPOSE_PROJECT_NAME = 'myportfolio-shell-test'
docker compose -f docker-compose/docker-compose.yml config --format json | Select-String '"name"'
Remove-Item Env:COMPOSE_PROJECT_NAME
```
Expected: `"name": "myportfolio-shell-test"`.

- [ ] **Step 8: Remove the temporary env file and verify the empty-value case fails**

```powershell
Remove-Item docker-compose/.env
Copy-Item docker-compose/.env.example docker-compose/.env
docker compose -f docker-compose/docker-compose.yml config --format json
Remove-Item docker-compose/.env
```
Expected: non-zero exit with the custom message (an empty value counts as unset).

- [ ] **Step 9: Ignore the per-checkout env file**

Append to the end of `.gitignore`:
```gitignore
######################
# Docker Compose
######################
docker-compose/.env
```

- [ ] **Step 10: Verify Git sees the example but not the real file**

```powershell
Copy-Item docker-compose/.env.example docker-compose/.env
git check-ignore -v docker-compose/.env
git status --short docker-compose/.env.example docker-compose/.env
Remove-Item docker-compose/.env
```
Expected: `git check-ignore` reports the new rule for `docker-compose/.env`; `git status` lists only `docker-compose/.env.example` as untracked.

- [ ] **Step 11: Confirm existing volumes are untouched**

```powershell
docker volume ls --filter name=docker-compose_ --format "{{.Name}}"
```
Expected: the pre-existing `docker-compose_*` volumes (e.g. `docker-compose_keycloak-data`) are still listed; nothing was removed or renamed by this task.

- [ ] **Step 12: Commit**

```powershell
git add docker-compose/docker-compose.yml docker-compose/.env.example .gitignore
git commit -m "fix(compose): require a per-checkout COMPOSE_PROJECT_NAME"
```

---

### Task 2: Document the per-checkout setup and volume consequence

**Files:**
- Modify: `docker-compose/README-DOCKER-COMPOSE.md:5` (after the Usage line)
- Modify: `docker-compose/README-DOCKER-COMPOSE.md:15-18` (volume-name sentence)

**Interfaces:**
- Consumes: `COMPOSE_PROJECT_NAME` and `docker-compose/.env.example` from Task 1.
- Produces: nothing consumed by code.

- [ ] **Step 1: Add the setup section after the Usage line**

After `Launch all your infrastructure by running: `docker compose up -d`.`, insert:
```markdown
## Before you start

Each checkout (the main checkout or a worktree) must use its own Compose project name, or stacks
share containers and volumes. Copy the example file and set a unique name:

```powershell
Copy-Item docker-compose/.env.example docker-compose/.env
# then edit docker-compose/.env, e.g. COMPOSE_PROJECT_NAME=myportfolio-fix-docker-compose-runtime
```

Compose loads `docker-compose/.env` automatically (the project directory is the directory of the
first `-f` file), and fails with a clear message when the variable is unset or empty. A shell-set
`COMPOSE_PROJECT_NAME` overrides the file. Named volumes are prefixed with the project name, so a
new name starts with empty volumes and Keycloak re-imports the realm from `./realm-config`.
```

- [ ] **Step 2: Update the volume-name sentence to reflect the variable**

Replace lines 15-18's first sentence so it no longer asserts the fixed `docker-compose_` prefix. New text:
```markdown
- Compose prefixes volume names with the project name set in `docker-compose/.env`:
  `<project>_keycloak-data` for this stack (e.g. `myportfolio-main_keycloak-data`),
  `gateway_keycloak-data` (gateway stack), `blog_keycloak-data` and `store_keycloak-data`
  (per-app stacks). All stacks publish host ports 9080/9443, so run one at a time.
```

- [ ] **Step 3: Verify the rendered commands are accurate**

```powershell
Select-String -Path docker-compose/README-DOCKER-COMPOSE.md -Pattern 'COMPOSE_PROJECT_NAME','Before you start','<project>_keycloak-data'
```
Expected: all three patterns found, with the `Before you start` heading before the Keycloak section.

- [ ] **Step 4: Commit**

```powershell
git add docker-compose/README-DOCKER-COMPOSE.md
git commit -m "docs(compose): document per-checkout COMPOSE_PROJECT_NAME"
```
