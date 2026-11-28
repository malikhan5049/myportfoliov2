# Root README Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a root `README.md` that orients contributors to this JHipster microservices monorepo and documents practical development setup.

**Architecture:** Single root documentation file summarizing the monorepo, linking to existing per-app READMEs and infra docs rather than duplicating generated content. Content is grounded in root `package.json`, `docker-compose/docker-compose.yml`, and per-app AGENTS/READMEs.

**Tech Stack:** Markdown, npm workspaces, JHipster 9.x reactive microservices (Spring WebFlux/Gradle), React/Vite microfrontends, Docker Compose, Consul, Keycloak.

**Spec:** Approved chat design (2026-11-29) - user requested root README with proposed sections and a practical quickstart "Setting up development environment" section.

## Global Constraints

- Factual commands only; prefer root npm workspace commands per `AGENTS.md`.
- Do not duplicate generated per-app README content; link to it.
- Include every UI/dev-facing string as plain documentation (no i18n concern for Markdown).
- Windows-aware notes where relevant (repo is on Windows/Dev Drive; `gradlew` on Windows).

## Review Focus

- Dev setup commands must match actual root `package.json` scripts and app workspace names.
- Ports/services/DBs must match AGENTS.md and docker-compose facts.
- "Setting up development environment" must be present as a heading and be practically actionable.
- No claims that contradict `AGENTS.md` (e.g., no system Gradle, no npm outside root).
- Links/paths referenced should exist in the repo.

---

### Task 1: Create root README

**Files:**
- Create: `README.md`
- Reference: `package.json`, `docker-compose/docker-compose.yml`, `docker-compose/README-DOCKER-COMPOSE.md`, `AGENTS.md`, `gateway/README.md`

**Interfaces:**
- Consumes: Existing repo facts (scripts, ports, services, app layout).
- Produces: `README.md` at repo root with required sections.

- [ ] **Step 1: Draft `README.md` with approved sections**

Create `README.md` with these sections:
1. `# myportfoliov2` (or repo name) + short overview
2. `## Architecture` - table of gateway/blog/store (kind, HTTP port, webapp dev port, DB, entities) and infra (Consul, Keycloak)
3. `## Prerequisites` - Node >= 24.21.0, npm, Java, Gradle wrapper (`gradlew`), Docker, Git
4. `## Setting up development environment` - practical quickstart: clone, `npm install`, start infra/DBs, run `npm run watch` or per-app watch, access URLs; include Keycloak/Consul notes and Windows Dev Drive note
5. `## Common commands` - root workspace commands for build/test/format/docker/e2e
6. `## Project structure` - key top-level dirs/files
7. `## Documentation` - links to per-app READMEs and docker-compose/k8s docs

- [ ] **Step 2: Verify content against repo facts**

Run: `node -e "const fs=require('fs'); const t=fs.readFileSync('README.md','utf8'); const req=['## Setting up development environment','gateway','blog','store','npm run watch','docker compose']; for(const r of req){ if(!t.includes(r)) { console.error('MISSING',r); process.exit(1);} } console.log('OK')"`
Expected: `OK`

- [ ] **Step 3: Verify referenced paths exist**

Run: `node -e "const fs=require('fs'); const p=['package.json','docker-compose/docker-compose.yml','docker-compose/README-DOCKER-COMPOSE.md','gateway/README.md','blog/README.md','store/README.md','AGENTS.md']; for(const f of p){ if(!fs.existsSync(f)) { console.error('MISSING',f); process.exit(1);} } console.log('OK')"`
Expected: `OK`

- [ ] **Step 4: Commit (if requested by user)**

```bash
git add README.md docs/superpowers/plans/2026-11-29-root-readme.md
git commit -m "docs: add root README with development setup guide"
```
