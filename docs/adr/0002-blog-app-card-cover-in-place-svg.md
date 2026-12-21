# ADR-0002: Keep the seeded Blog cover as an in-place static SVG asset

Status: Proposed
Date: 2026-12-21
Decision owner: Repository owner (solo developer)
Related: [Issue #46](https://github.com/malikhan5049/myportfoliov2/issues/46), [Blog App Card Cover Artwork — Design](../superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md), [Plan](../superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md), [App Card Cover Image Upload — Design](../superpowers/specs/2026-11-30-app-card-cover-upload-design.md), [ADR-0001](0001-agentic-sdlc-and-gated-autonomy.md)

## Context

The seeded Blog app card on the gateway landing page stores `cover_image_url = '/content/images/landing-blog-cover.svg'` via Liquibase changeset `20261130131000-1` (`gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml`). Its rollback clears only that exact URL, and `AppCardSeedIT`/`AppCardCoverChangelogIT` assert the URL. The owner asked for a more relevant Blog cover because the current artwork is generic overlapping-card line art. Admin uploads store raster data URLs in the same column and override the seeded default; the gray `landing-default-cover.svg` is only a null-cover runtime fallback. Service covers follow a static hand-authored SVG convention under `gateway/src/main/webapp/content/images` with `viewBox="0 0 480 160"`.

## Decision

Keep the existing asset path and replace the contents of `gateway/src/main/webapp/content/images/landing-blog-cover.svg` in place with a hand-authored 480×160 decorative blog-journal SVG (blue gradient, open journal pages, text-line bars, tag pills, `data-artwork="blog-journal"`). Make no database, API, module-federation, upload or i18n changes. Guard the asset contract with a Vitest fs test and an owner visual check.

## Consequences

### Positive

- No database migration, rollback-predicate change or integration-test URL update; existing seeded rows and any environments that already ran the seed pick up the new artwork after an asset rebuild.
- Matches the existing static-default convention and keeps the default fallback/admin-upload behavior intact.
- Deterministic frontend guard prevents accidentally deleting or reverting the asset contract.

### Trade-offs and risks

- The filename is not content-hashed, so browsers or proxies may serve stale cached art after deploy.
- Artwork appearance is subjective and cannot be fully asserted by a test.

### Mitigations

- Rebuild/restart and hard-refresh during owner smoke; note the cache behavior in the PR.
- Owner reviews the rendered landing card and can request one artwork iteration while path/URL stays unchanged.
- Tests pin the asset path, viewBox, ARIA attributes, gradient id and artwork marker; existing tests pin fallback/upload behavior.

## Alternatives considered

- **New filename with a Liquibase changeset:** requires a new forward-only changeset, `master.xml` registration, rollback update and changed `AppCard*ChangelogIT` for a purely visual change; rejected as heavier and riskier than in-place replacement.
- **Raster image/data-URL seed:** touches DB rows, increases row payloads and conflicts with the existing static-seeded-cover design; rejected.
- **External image URL:** adds network availability, privacy and dependency risk; rejected.

## Follow-ups

- If cache-busting becomes a practical problem, introduce a hashed cover filename with a forward-only Liquibase changeset and updated rollback/integration tests.
- Other service covers can be refreshed with the same in-place static SVG pattern if the owner requests it.
