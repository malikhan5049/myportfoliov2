# Blog App Card Cover Artwork — Design

Date: 2026-12-21  
Status: Draft for approval  
Scope: Replace the seeded Blog app card cover artwork with a blog-journal themed decorative SVG at the existing asset path.  
Related: [Issue #46](https://github.com/malikhan5049/myportfoliov2/issues/46), [App Card Cover Image Upload — Design](2026-11-30-app-card-cover-upload-design.md), [ADR-0002](../adr/0002-blog-app-card-cover-in-place-svg.md), [Plan](../plans/2026-12-21-blog-app-card-cover-artwork.md), [gateway/AGENTS.md](../../../gateway/AGENTS.md)

## Intent

The Blog card on the gateway landing page currently uses generic overlapping-card line art (`landing-blog-cover.svg`) that reads like a placeholder. The owner asked for a more relevant Blog image. Replace the artwork with a blog-specific journal/post motif at the same URL so existing seeded rows, rollback predicates and integration-test expectations stay valid.

## Goals

- `G1`: Replace `gateway/src/main/webapp/content/images/landing-blog-cover.svg` contents with a hand-authored, blog-journal themed 480×160 decorative SVG.
- `G2`: Preserve the existing seeded URL `/content/images/landing-blog-cover.svg`, Liquibase rollback predicates, null-cover fallback to `landing-default-cover.svg`, and admin-uploaded data-URL override behavior.
- `G3`: Add a deterministic Vitest guard for the asset path, viewBox, accessibility attributes, gradient and blog-journal marker.
- `G4`: Record the decision in this spec and ADR-0002 and the implementation steps in the plan.

## Non-goals

- No new filename, no Liquibase changeset, and no edit to `master.xml` or applied changesets.
- No `blog` service code changes; the blog remote does not own AppCard rendering.
- No module-federation, route, shared-import or i18n bundle changes.
- No changes to other service covers or the default fallback cover.
- No raster/AI-generated upload pipeline, external asset URLs or DB data-URL seed.

## Context and verified baseline facts

- `gateway/src/main/webapp/app/modules/landing/app-card.tsx` renders the cover as `card.coverImageUrl || DEFAULT_COVER_SRC` with `alt=""`. `DEFAULT_COVER_SRC` is `/content/images/landing-default-cover.svg`, a gray fallback used only when a row has no cover.
- The seeded Blog card row points to `/content/images/landing-blog-cover.svg` via `gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml` (`20261130131000-1`), whose rollback clears only that exact URL.
- `gateway/src/main/resources/config/liquibase/master.xml` includes the cover seed changelog after the AppCard schema/seed changesets.
- `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardSeedIT.java` and `AppCardCoverChangelogIT.java` assert the URL `/content/images/landing-blog-cover.svg` (not the artwork bytes).
- The Issue screenshot matches the existing blue-gradient, white-rectangle and blue-bar `landing-blog-cover.svg`, not the gray default fallback.
- Service covers (`landing-store-cover.svg`, `landing-orders-cover.svg`, `landing-payments-cover.svg`, `landing-mfg-cover.svg`) use `viewBox="0 0 480 160"`, `role="img" aria-hidden="true" focusable="false"`, a diagonal opacity gradient, translucent white shapes and accent-colored bars, with no text.
- `gateway/AGENTS.md` static-content rule: seeded cover images live in `gateway/src/main/webapp/content/images`; `gateway/vite.config.ts` copies `content/images/*` to the `content/images` build destination; `/content/**` is `permitAll`.
- `gateway/src/main/webapp/app/modules/landing/app-card.density.spec.ts` guards `.landing--compact .app-card-cover` `height: 9.5rem`; `app-card.spec.tsx` guards fallback/upload behavior; `gateway/vite.config.ts` and `microfrontend-wiring.spec.ts` cover static copy and federation wiring.
- `docs/superpowers/specs/2026-11-30-app-card-cover-upload-design.md` already chose static SVG defaults for seeded cards and raster data-URL uploads; uploads reject SVG by type validation.

## Design decisions

1. **Replace the SVG contents in place at the existing path.** The URL `/content/images/landing-blog-cover.svg` is already stored in seeded rows and asserted by backend tests; replacing the file artwork updates every environment after asset rebuild with no database migration, no changeset rollback risk and no test URL changes.
   - Rejected: a new filename (`landing-blog-cover-v2.svg`) would require a new date-prefixed Liquibase changeset registered in `master.xml`, rollback handling, and updated `AppCardSeedIT`/`AppCardCoverChangelogIT` for a purely visual change.
   - Rejected: raster/data-URL seeding would touch DB rows and violate the existing static-default convention; admin uploads remain raster data URLs by design.
   - Rejected: external image URLs add network/privacy/dependency risk.
2. **Artwork contract.** Hand-authored SVG at `gateway/src/main/webapp/content/images/landing-blog-cover.svg`:
   - Root attributes: `xmlns="http://www.w3.org/2000/svg"`, `viewBox="0 0 480 160"`, `role="img"`, `aria-hidden="true"`, `focusable="false"`, `data-artwork="blog-journal"`.
   - Gradient `landingBlogCoverGradient` (`#0d6efd` 0.28 → `#6ea8fe` 0.10) over a 480×160 background rectangle.
   - Blog-journal motif: two translucent white rounded page panels forming an open journal with a blue center spine `<path>` and blue headline/text-line bars on both pages, plus two white tag pills with blue dots left and right.
   - Palette stays in the blog blue family consistent with the prior cover and distinct from store green, orders purple, payments cyan and mfg teal; no text, scripts, external references or uploaded content.
3. **Deterministic guard plus owner visual check.** Add `gateway/src/test/javascript/app/landing-blog-cover.spec.ts` (Vitest, node:fs like `microfrontend-wiring.spec.ts`) asserting the asset path exists, root viewBox/ARIA/gradient attributes, `data-artwork="blog-journal"` and absence of the default cover gradient id. The old asset fails RED because it lacks `data-artwork`; the new asset passes GREEN. Owner inspects the rendered Blog card on the gateway landing page.

## Affected areas

- `gateway`: static cover asset `gateway/src/main/webapp/content/images/landing-blog-cover.svg`; new frontend test under `gateway/src/test/javascript/app/`.
- `blog`: not affected (no code, no assets, no federation change).
- `cross-cutting / docs / infra`: spec, ADR-0002, ADR index row and plan records only.

## Constraints, assumptions, risks and mitigations

- **Module federation/UI risk flag:** no module-federation config, remote expose, route, shared import or i18n bundle changes; `microfrontend-wiring.spec.ts` and existing landing specs remain guards.
- **Same-path caching:** unhashed URL may be cached by browsers/proxies after deploy; mitigations are rebuild/restart and hard refresh during owner smoke, with a note in the PR; a future hashed filename would need an ADR follow-up and migration.
- **Artwork subjectivity:** owner reviews the rendered card visually; one artwork iteration is allowed in the PR while keeping path/URL unchanged.
- **Admin uploads:** rows with uploaded data-URL covers keep overriding the seeded SVG; do not modify seeded rows or upload validation.
- **Accessibility:** SVG remains decorative with `aria-hidden="true" focusable="false" role="img"`; the cover `<img>` keeps `alt=""`.
- **Secrets/untrusted input:** no secrets, card data or Issue text copied into the asset; SVG is hand-authored with no scripts or external refs.
- **Assumption:** existing seeded DB rows already reference `/content/images/landing-blog-cover.svg`; environments that never ran `20261130131000_seed_default_app_card_covers.xml` still show the gray fallback (not changed by this design).

## Acceptance criteria → verification

- **AC1:** Given the gateway landing page is loaded, the Blog card's cover `<img>` resolves to `/content/images/landing-blog-cover.svg` and that file contains the new blog-specific SVG artwork with `viewBox="0 0 480 160"`.
  - Verification: `landing-blog-cover.spec.ts` (asset path, root attributes, gradient, `data-artwork="blog-journal"`, no default gradient) plus owner visual check on the rendered landing page.
- **AC2:** Given the gateway webapp tests run, `npm run webapp:test --workspace gateway` passes.
  - Verification: full gateway Vitest suite run.
- **AC3:** Given no database rename occurs, existing seeded `cover_image_url` values and rollback predicates remain unchanged.
  - Verification: `git diff` shows no changes under `gateway/src/main/resources/config/liquibase/`; `npm run backend:unit:test --workspace gateway` keeps `AppCardSeedIT` and `AppCardCoverChangelogIT` green.

## Testing, evals and delivery

- Deterministic commands (implementation only):
  - `npm run webapp:test --workspace gateway` → AC1/AC2 + existing app-card/density/upload/wiring suites.
  - `npm run backend:unit:test --workspace gateway` → AC3 (Docker/Testcontainers needed).
  - `npm run build --workspace gateway` → production build includes the Vite-copied asset.
  - `npx prettier --check` on changed supported files, `node scripts/ci/verify-changed-format.mjs <base> HEAD`, `node scripts/security-scan.mjs <base> HEAD`, `git diff --check`.
- Agent eval seeds: not applicable — no skill, prompt, rule, router or eval change.
- Delivery: isolated feature branch/worktree from `main`, TDD test first, PR using `.github/PULL_REQUEST_TEMPLATE.md` with actual verification output, fresh independent `sdlc-review`, owner merge, branch-end retrospective and ledger update. No release/deploy action.

## Rollback / observability

- Rollback: `git revert` the asset commit restores the previous SVG; no DB migration or data cleanup needed.
- Observability: owner visual smoke of the gateway landing Blog card after rebuild; no new telemetry; existing CI `scope`/`validate`/`test` jobs cover formatting, security scan, validators and gateway tests/build.
