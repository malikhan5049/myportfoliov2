# Payments landing menu links: derive from the generated entity menu

- **Date:** 2026-12-06
- **Status:** approved
- **Scope:** `payments` webapp, plus restoring the throwaway `Payment` entity in `payments`

## Intent

The payments app card in the gateway service catalog renders "No menu links" even though the entities
dropdown shows a `Payment` entry. The two places are fed by unrelated files:

- `<app>/entities/menu.tsx` — written by the JHipster entity sub-generator (needled), read by the gateway's
  Entities dropdown via the `./entities-menu` expose.
- `<app>/landing/menu-links.tsx` — hand-written, read by the gateway's app card via the `./landing-menu-links`
  expose (`gateway/app/modules/landing/load-landing-menu-links.ts`).

`blog`, `store` and `orders` keep the second file in sync by hand. In `payments` the list is an empty array on
purpose, guarded by a spec that asserts it must stay empty, so a generated `Payment` shows in the Entities
dropdown but the card still says "No menu links".

A 2026-12-06 throwaway validation generated a `Payment` entity, hit exactly this drift (the guard failed on the
generated menu link), and deleted the entity afterwards per an "accept as finding, clean up" decision. Only the
gitignored `payments/build/` output survived, so the running payments instance still serves a `Payment` entity
that no longer exists in source — the visible symptom that opened this work.

## Goals

- A `jhipster entity <Name>` run in `payments` makes the entity appear in the app card menu with no manual edit.
- Labels stay translated — no hardcoded strings — reusing the entity translations the generator already emits.
- Specs fail if the derived links drift from the generated entity source.
- Restore `Payment` in source so the payments card shows its entity again, exactly as the other three services do.

## Non-goals

- No change to `blog`, `store`, `orders` or the gateway.
- No new build step, Vite plugin or codegen script.
- No change to the two "Error loading component" boxes in the gateway entities flyout (separate issue).

## Anti-goals

- A hand-maintained `paymentsLanding.menu.*` list that drifts again on the next entity.
- Keeping the entity only in `payments/build/` and the dev database.

## Constraints

- `landing/menu-links.tsx` runs in the browser (module-federation remote), so it cannot use `fs`.
- The gateway mounts only this remote's `entities/routes.tsx` under `payments/*`; every link must have a matching
  mounted route or it 404s silently.
- `AGENTS.md`: add entities only through the entity sub-generator; use the generator's needles; never regenerate an
  app; every UI string needs an i18n key.
- `registerTranslations()` merges the app's `i18n/<locale>/*.json` verbatim into the host `TranslatorContext`, so
  generated keys such as `global.menu.entities.paymentsPayment` resolve in the gateway card.
- The payments dev database already has the `payment` table and the `20261206120000-*` rows in
  `databasechangelog`, but that changelog file no longer exists in source; the regenerated changelog will carry a
  new timestamp and must be applied to a clean schema.

## Approaches

- **A (chosen): derive at module load via Vite `?raw`.** Import `../entities/menu.tsx?raw`, extract each
  `<MenuItem … to="/payments/…">` together with its `<Translate contentKey="…">`, and export the result. Smallest
  wiring, no build step, automatic. Cost: parses generator output text and inlines the menu source into the bundle.
- **B: build-time codegen.** Emit `menu-links.generated.ts` from `entities/menu.tsx` via a Vite plugin or prebuild
  script. No runtime parsing and reusable across apps, but adds build/test wiring and a committed generated file.
- **C: spec-driven sync only.** Keep the hand-written list and make the spec fail when an entity is missing a link.
  Minimal and matches the repo's hand-written-contract philosophy, but nothing appears automatically.

A was picked because the request is that a generated entity shows up in both places without a manual step, and the
repo already trusts source-regex parsing in these same specs.

## Design

0. **Restore the `Payment` entity** — run the entity sub-generator in `payments/` with the schema recovered from the
   surviving build artifacts (`build/resources/main/config/liquibase/changelog/20261206120000_added_entity_Payment.xml`,
   `fake-data/payment.csv`, `PaymentStatus.class`):
   - `reference` — String, required, maxlength 100
   - `amount` — BigDecimal, required
   - `currency` — String, required, maxlength 3
   - `status` — enum `PaymentStatus` (`PENDING`, `COMPLETED`, `FAILED`), required
   - `createdAt` — Instant, required
   - no relationships; generator defaults for pagination/DTO/service layer (the old build had no `PaymentService`).
   Before restarting the app, reset only the payments dev schema (`drop schema public cascade` +
   `create schema public` in `payments-postgresql-1`) so the new changeset applies cleanly.
1. **`payments/src/main/webapp/app/landing/menu-links.tsx`**
   - `import entityMenuSource from '../entities/menu.tsx?raw';`
   - Export `parseEntityMenuLinks(source: string): LandingMenuLink[]` — match
     `/<MenuItem\b[^>]*\bto="([^"]+)"[^>]*>\s*<Translate\s+contentKey="([^"]+)"/g`, keep `/payments/...` paths only,
     and build `{ id: last path segment, labelKey: contentKey, to }`.
   - `export const landingMenuLinks = parseEntityMenuLinks(entityMenuSource);`
   - Keep the async default export and the top-level `registerTranslations()` (labels must be registered before the
     host renders the card).
   - Replace the "deliberately empty" doc block with a derivation note; keep the gateway-reachability note.
2. **`payments/src/main/webapp/app/typings.d.ts`** — add `/// <reference types="vite/client" />` so `?raw` imports
   type-check.
3. **`payments/src/main/webapp/app/landing/menu-links.spec.tsx`**
   - Delete the test that hardcodes "no links while payments has no gateway-reachable route".
   - Add a fixture-based unit test for `parseEntityMenuLinks` (a generated menu block, including the
     `prettier-ignore` one-line `<MenuItem …>` shape).
   - Keep the drift guard, corrected: derived `to` values must equal the paths read from `entities/menu.tsx`, each
     under `/payments/…`, and each must normalize (strip the `payments` client root) to a path mounted by
     `entities/routes.tsx`. The old spec unioned menu paths and mounted route paths into one list, which cannot be
     satisfied because the generator writes the menu path with the client root (`/payments/payment`) and the route
     without it (`/payment/*`).
   - Relax the label assertion to the generated namespace `/^global\.menu\.entities\./`, and resolve each key
     against the merged en bundle (`i18n/en/global.json` for generated keys, `i18n/en/landing.json` otherwise);
     keep the non-vacuous "all landing.json keys are under `paymentsLanding.`" check.
   - Keep unique-id and module-contract tests.
4. **No gateway change.** `load-landing-menu-links.ts` already reads the default export.

## Risks

- The generator could change its JSX shape. Mitigated by the fixture test plus the spec equality assertion between
  the parsed links and the independently parsed entity paths.
- The raw menu source (~1–2 KB) ships inside the remote bundle. Accepted.
- Card labels now use `global.menu.entities.*` instead of `paymentsLanding.menu.*`. Accepted; the generated keys are
  app-unique and already registered.
- Reset of the payments dev schema destroys local dev data for this service only. Accepted; the schema is generated.
- Stale `payments/build/` output can mask a broken source tree until the next build. Verification rebuilds.
- Regeneration must reproduce the same entity shape; if a field or option differs, the card and API still work but
  the schema may differ from the throwaway. Accepted.

## Verification

- `npm run webapp:test --workspace payments`
- `npm run backend:unit:test --workspace payments` (Docker running; PostgreSQL Testcontainers)
- `npm run build --workspace payments` (proves `?raw` resolution and the federation build)
- `npm run webapp:test --workspace gateway` (includes `microfrontend-wiring.spec.ts`)
- `npm run prettier:check --workspace payments`
- Manual: rebuild payments, restart it, open the gateway landing page and confirm the Payments card menu lists
  `Payment` and navigates to `/payments/payment`.
