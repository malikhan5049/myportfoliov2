---
name: jhipster-add-entity
description: Use when adding, updating, or regenerating a JHipster entity in a monolith, microservice, or gateway — fields, relationships, and whether the client UI is generated in the owning app or on the gateway. Works in any JHipster project.
---

# Adding a JHipster entity

**Core principle:** Create and change entities through the JHipster entity sub-generator; never hand-write generated layers.

## Unattended / CI runs

In unattended/CI runs, the issue/plan specification is authoritative; do not wait for interactive prompts or approval; choose non-interactive flags where applicable; record any assumptions in the PR description and never block waiting for input.

## FIRST — read the project's conventions

Before running anything: read the project's `AGENTS.md` / `CLAUDE.md` (including
per-service ones), every `*.jdl`, each app's `.yo-rc.json`, and `.jhipster/`.
If this repo ships its own conventions skill, load it and apply it. **Repo
rules win over this skill and over jhipster.tech.**

- **Sub-generator repo:** create and change entities with `jhipster entity`
  only; do not edit the scaffold JDL or regenerate existing apps.

## When to use

Add or change an entity, its fields or relationships, or regenerate it in a
monolith, microservice, or gateway. Do **not** use this for a new app or
service — load `jhipster-create-microservice` instead.

## Workflow

1. **Follow the path the repo mandates:**
   - Interactive: `jhipster entity <entityName>`. Options: `--table-name`,
     `--angular-suffix` (Angular clients only), `--client-root-folder`,
     `--regenerate` (no questions), `--skip-server`, `--skip-client`,
     `--skip-db-changelog`, `--db` (only with `--skip-server`).
   - JDL import, where the JDL is authoritative: `jhipster jdl <file>.jdl`.
     `--json-only` writes only `.jhipster/*.json`; `--force` regenerates
     everything and **overwrites local changes**; by default only changed
     entities are regenerated.
   - Per-entity config lives in `.jhipster/<entity>.json`.
2. **Generate in the app that owns the entity.** Read that app's `.yo-rc.json`
   (`clientFramework`, and on gateways `microfrontends`) and check whether
   `src/main/webapp` exists. JHipster generates client layers only for an app
   that has a client: a backend-only microservice has no webapp, so only
   server code is generated there; an app with its own webapp gets the
   entity's server **and** client code in that same app. Never infer
   "microservice ⇒ no front-end" — check the app.
3. **Gateway UI only when the architecture puts it there.** In the classic
   layout the gateway hosts the client and a server-only microservice has
   none: re-run `jhipster entity` on the gateway, answer "use an existing
   JHipster configuration from a microservice" with the microservice's
   `.jhipster/<entity>.json`, and note that `--client-root-folder` defaults
   to the microservice name on gateways (empty for monoliths). In a
   microfrontend repo the owning app's UI _is_ the entity UI — it exports
   `./entities-routes` and `./entities-menu` from
   `module-federation.config.ts` and the gateway lazy-loads them
   (`loadRemote('<app>/entities-routes')`). Generating on the gateway as well
   duplicates the entity; generate there only for gateway-owned data.
4. **Regeneration:** re-running for an existing entity offers regenerate /
   add fields / remove fields / exit. Bulk regenerate all entities:
   - cmd.exe: `for %f in (.jhipster/*) do jhipster entity %~nf --force`
   - PowerShell: `Get-ChildItem .jhipster -Filter *.json -File | ForEach-Object { jhipster entity $_.BaseName --force }`
   - bash: `for f in .jhipster/*.json; do jhipster entity "$(basename "$f" .json)" --force; done`
     Omit `--force` to be prompted when files have changed.
5. **Verify what was generated:** DB table + Liquibase changeset, JPA entity,
   Spring Data repository, REST controller with CRUD, client
   router/component/service + view, and integration/performance tests.
   Relationships add a foreign key plus client relationship handling. In a
   microfrontend app also confirm the entity is wired into
   `app/entities/routes.tsx`, `app/entities/menu.tsx` and
   `app/entities/reducers.ts`, and that `module-federation.config.ts` still
   exposes `./entities-routes` and `./entities-menu`.
6. **Finish:** run the project's tests for the touched apps. If a
   generated-entity test fails validation, fix the **test data** — never the
   test architecture (apply the repo's convention if it has one). For field
   or relationship syntax and anything else not covered here, load
   `jhipster-docs`.

## Common mistakes

| Mistake                                                                   | Reality                                                                                                                              |
| ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| Hand-editing generated layers                                             | Regenerate via the entity sub-generator; manual edits are overwritten                                                                |
| Running `jhipster jdl --force` where local entity edits exist             | `--force` overwrites all local changes to entity files                                                                               |
| Editing a repo's original scaffold JDL instead of using the sub-generator | The scaffold JDL records history; new entities go through `jhipster entity`                                                          |
| Assuming a microservice has no front-end                                  | Check `.yo-rc.json` (`clientFramework`, `microfrontends`) and `src/main/webapp`; a microfrontend service generates its own client UI |
| Also generating the entity UI on the gateway in a microfrontend repo      | The owning app owns its UI and exposes it as a federation remote; a gateway copy duplicates the entity                               |

## Quick reference

| Need                                                       | Do                                                                                        |
| ---------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| New or changed entity                                      | `jhipster entity <Entity>` in the owning app                                              |
| Bulk regenerate                                            | Run the loop in step 4                                                                    |
| Import a JDL                                               | `jhipster jdl <file>.jdl` (add `--json-only` for config only)                             |
| Microfrontend entity UI                                    | Generate in the owning app; it exports `./entities-routes` and `./entities-menu`          |
| Gateway UI for a server-only microservice (classic layout) | Re-run `jhipster entity` in the gateway with the microservice's `.jhipster/<entity>.json` |
| Uncovered detail                                           | Load `jhipster-docs`                                                                      |
