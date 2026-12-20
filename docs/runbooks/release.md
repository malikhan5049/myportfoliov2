# Release and rollback runbook

Date: 2026-12-21
Status: Draft for approval
Related: [Approval Matrix](../agentic-sdlc/approval-matrix.md), [Architecture spec](../superpowers/specs/2026-12-20-agentic-sdlc-architecture.md), [Baseline report](../superpowers/reports/agentic-sdlc-baseline.md), [Testing and CI](../agentic-sdlc/testing-and-ci.md), [Release workflow](../../.github/workflows/release.yml)

Purpose: repeatable local-Docker-Compose release path with recorded owner gates, smoke checks, rollback and Kubernetes-readiness validation. Local Docker Compose is today's configured "production" target; Kubernetes remains manifest-validated only until a real host/cluster/domain is chosen. The approval matrix is authoritative for every gated action.

## Release preconditions

- [ ] GitHub Issue root linked with approved scope; PRs merged to `main`; CI green on the release commit.
- [ ] Recorded owner approval for the **release tag/publish** and **Compose deploy** in the Issue/release record (Approval matrix `Create release tag or publish` + `Deploy to local Docker Compose "production"`).
- [ ] Version chosen as a semver tag (`vMAJOR.MINOR.PATCH`, optional prerelease suffix); working tree clean; `origin/main` up to date at the release commit.
- [ ] Secrets/environment config prepared by the owner outside git: `docker-compose/.env` from `.env.example` with unique `COMPOSE_PROJECT_NAME`; no `.env` or credentials committed.
- [ ] `keycloak:9080` is resolvable from the browser (hosts entry or equivalent); Boot 4.1 property names remain correct (e.g. `spring.mongodb.*`).
- [ ] Previous known-good commit/image state and rollback owner are recorded.

## Build and verify artifacts

1. From the release checkout on `main`:

   ```sh
   npm ci
   npm run build
   npm run java:docker
   ```

   `npm run java:docker` runs Jib image builds for all six apps (`gateway`, `blog`, `store`, `orders`, `payments`, `mfg`). Use `npm run java:docker:arm64` only when the target architecture requires it.

2. Generate the release manifest (version, commit, workspace versions, package-lock hash) and archive it with the run evidence:

   ```sh
   node scripts/release/write-manifest.mjs v0.1.0 > release-manifest.json
   ```

   The optional manual `Release` workflow (`workflow_dispatch`, protected `release` environment) runs this same build/manifest preflight and uploads `release-manifest.json` as an artifact. It does not push/deploy without the owner-controlled release steps and environment approval; publish/deploy secrets remain owner-only.

3. Optional tag/release (owner-only action, recorded approval required): create the annotated tag and GitHub release notes from `main`; link the release/Issue. Do not create/publish a tag automatically from an agent.

4. Capture image metadata (IDs/tags/checksums) from `docker images` for the six app images. SBOM/provenance generation is enabled only when the owner approves the release tooling for M5; record checksums now and attach SBOM/provenance when configured.

## Deploy to local Compose "production" (owner-approved)

1. Confirm recorded approval and a clean `docker-compose/.env` with unique `COMPOSE_PROJECT_NAME` (do not reuse another checkout's project).
2. Start/update the configured stack:

   ```sh
   npm run docker-compose
   ```

   Compose waits for health. For a fresh checkout the named volumes are prefixed by `COMPOSE_PROJECT_NAME`; the owner decides whether to reuse legacy `docker-compose_*` volumes (never delete volumes without owner-approved destructive action).

3. Run smoke checks and record actual output:
   - `docker compose -f docker-compose/docker-compose.yml ps` — all expected services healthy.
   - Gateway `http://localhost:8080`, service ports `8081`–`8085` and dev ports `9000`–`9005`, Keycloak `9080` as configured.
   - Sign-in works (browser resolves `keycloak:9080`); landing app cards load; service readiness endpoints respond.
   - No unexpected exceptions/secrets in logs. Never paste secrets/card data into the release record.
4. Record the release/deploy record on the Issue: version/tag, commit SHA, CI run, manifest/artifact path, image metadata/checksums, Compose smoke output, owner approval evidence (what/who/where/basis), timestamp and rollback note.

## Rollback and incident recovery

Owner approval is required before rollback. Agent may propose/execute after recorded approval only.

1. Stop/remove the bad deployment without deleting data volumes: `npm run docker-compose:down` (`docker compose ... down`, **not** `down -v`).
2. Revert to the previous known-good commit/tag/images or revert the offending PR through a new PR; rebuild/start with the prior commit's `npm run java:docker` / `npm run docker-compose` as appropriate.
3. If a schema change was applied, follow the recorded forward-recovery plan; never hand-edit applied Liquibase changesets or discard volumes without explicit owner approval.
4. Re-run smoke checks; record incident timeline, detection, rollback duration, data impact and follow-up retro/lessons in the Issue and `docs/superpowers/retrospectives.md` per `plan-retrospectives`.

## Kubernetes-ready branch (no cluster yet)

- Kustomize covers all six apps plus Consul/namespace (`kubernetes/kustomization.yml`).
- `skaffold.yml` now targets all six artifacts and current API; validate with `skaffold schema`/`skaffold build --dry-run` only if the Skaffold binary is available, and validate manifests with `kubectl kustomize kubernetes` (or `./kubectl-apply.sh -k --dry-run` equivalent) on a machine with the tools. Do not claim a K8s deployment until a real host/cluster/domain is selected and owner-approved; K8s applies remain owner-only.
- If tooling is unavailable in the release environment, record the unmet K8s validation as an explicit follow-up/blocker in the release record; do not silently skip it.

## Release record template (Issue comment)

```markdown
## Release / Deploy record — <version>

- **Issue / PRs:** <links>
- **Commit:** <sha>
- **Approval evidence:** <what/who/where/basis>
- **Artifacts:** <manifest path/artifact link, image tags/checksums, CI run>
- **Compose project:** `<COMPOSE_PROJECT_NAME>` (unique; `.env` not committed)
- **Smoke checks:** <commands + actual results>
- **K8s validation:** <kustomize/skaffold result or explicit blocker>
- **Rollback plan / result:** <revert/image rollback; data notes>
- **Retro / follow-ups:** <links>
```
