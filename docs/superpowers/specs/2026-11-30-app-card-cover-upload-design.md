# App Card Cover Image Upload — Design

Date: 2026-11-30  
Status: Draft for approval

## Intent and why

The catalog cards for Blog and Store currently show the same generic gradient placeholder because their `cover_image_url` values are null. The user wants each app card to have its own default image and wants to be able to upload a new cover image for any app card. Uploads must persist on the server and be visible to other users.

## Goals

- Add an optional cover image upload to the Add Service dialog.
- Add an admin-only edit action at the top-right of the cover image on app cards; clicking it opens a file picker for that card’s cover.
- Persist uploaded images server-side via a base64 data URL stored in the existing `cover_image_url` field.
- Add distinct default cover images for the seeded Blog and Store cards.
- Keep the existing authorization model: reads require authentication, writes require `ROLE_ADMIN`.
- Keep every UI string in i18n (`gateway/src/main/webapp/i18n/en/landing.json` is the only locale).

## Non-goals

- No avatar upload; `developer_avatar_url` stays untouched.
- No multipart endpoint, filesystem upload directory, or dedicated BLOB table.
- No image cropping, resizing, transformation, or server-side processing.
- No public/unauthenticated upload path.
- No fix for the separate literal `Added LL` date-format issue observed in the screenshot.

## Constraints

- Gateway uses Spring WebFlux + Spring Data R2DBC. There is no AppCard DTO or service class; the entity is used directly as the REST request/response body.
- `cover_image_url` is currently nullable `varchar(255)`, seeded Blog/Store rows leave it null, and `AppCardSeedIT` asserts null.
- `AppCardResource` POST/PUT/PATCH/DELETE require `ROLE_ADMIN`; GET list/detail require authentication only via the global `/api/**` rule.
- CSP already permits data URLs for images: `img-src 'self' data:` in `gateway/src/main/resources/config/application.yml:229`.
- No `spring.codec.max-in-memory-size` is configured; WebFlux’s default is too small for a base64 image body, so it must be raised.
- Vite serves `/content/images/...` from the webapp root in dev, and Gradle copies the built webapp into `static/` for production. Static default images can use the existing import path.
- JHipster frontend utilities already include `toBase64(file, callback)` in `gateway/src/main/webapp/app/shared/jhipster/data-utils.ts`.
- `AppCard` is not rendered directly by `landing.tsx`: `landing.tsx` renders `WidgetBoard`, `widget-mode.tsx` renders `AppCardGrid`, and `app-card-grid.tsx` renders `AppCard`. Any new callback/prop must be threaded through that chain.
- The generated `app-card.reducer.ts` exports `getEntities`, `createEntity`, `updateEntity`, `partialUpdateEntity`, and `deleteEntity`; mutating thunks already refresh entities via `getEntities({})`. `landing.tsx` merges Redux entities into local `cards` with incoming entities winning by id, so local-only edits would revert on pagination.

## Approaches considered

1. **Base64 data URL in existing `cover_image_url` column (chosen).** Reuse POST/PATCH and existing admin authorization; widen the column to a text/clob type; convert files in the browser with `toBase64`. Simplest implementation and no new upload infrastructure. Trade-off: larger DB rows and card payloads, so file size must be capped.
2. **Multipart endpoint + filesystem upload directory.** Add a Spring WebFlux `FilePart` endpoint, upload-dir config, static resource handler/proxy, and read access rules. Keeps the DB small but adds significant backend and deployment state management.
3. **Dedicated BLOB table + image-serving endpoint.** Most robust across instances but the heaviest change with R2DBC and unnecessary for this catalog.

Approach 1 was chosen because the repository has no upload infrastructure and the existing entity/REST endpoints already expose `coverImageUrl`.

## Design

### Backend and schema

- Add Liquibase changelog `gateway/src/main/resources/config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml` and register it in `master.xml` after `20261130120000_point_internal_cards_at_service_origins.xml`. It alters `app_card.cover_image_url` from `varchar(255)` to `${clobType}` (nullable). Its rollback first sets all `cover_image_url` values to null, then restores `varchar(255)`, so rollback remains executable after uploads.
- Add `spring.codec.max-in-memory-size: 4MB` under `spring:` in `gateway/src/main/resources/config/application.yml` so base64 bodies are accepted.
- Add `@Size(max = 2_000_000)` to `AppCard.coverImageUrl` and add `@Valid` to the PATCH method parameter. POST/PUT already have `@Valid`; PATCH currently has only `@NotNull`, so without this the size annotation would not be enforced on the card-edit path. No custom regex is added; the backend validates length, while the frontend validates image type.
- Do not add a new endpoint. The Add Service dialog sends `coverImageUrl` in the existing POST body; the card edit overlay sends it via the existing PATCH `/api/app-cards/{id}` with `application/merge-patch+json`.

### Default images and seed data

- Add two static SVG assets under `gateway/src/main/webapp/content/images/`:
  - `landing-blog-cover.svg` — simple blog/posts/tags motif.
  - `landing-store-cover.svg` — simple products/catalog motif.
  - Both use the same 480×160 viewBox and decorative style as the existing fallback covers; no external assets.
- Add Liquibase changelog `gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml` and register it after the enlargement changelog. It updates `cover_image_url` to `/content/images/landing-blog-cover.svg` where `service_key = 'blog'` and `/content/images/landing-store-cover.svg` where `service_key = 'store'`, with rollback restoring null. This runs after the existing seed changelog that deletes/reinserts rows.
- Update `AppCardSeedIT` to assert the two new default URLs instead of null. Leave fake-data CSV unchanged.

### Frontend

- Add a shared helper `gateway/src/main/webapp/app/modules/landing/cover-upload.ts`:
  - `MAX_COVER_BYTES = 1024 * 1024`.
  - `ACCEPTED_COVER_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp']` — SVG uploads are rejected so only raster data URLs are stored; the seeded SVG defaults are served as static files and are unaffected.
  - `validateCoverFile(file: File): string | null` — requires an accepted type and rejects files over the cap; returns an i18n key or null.
  - `readCoverAsDataUrl(file: File): Promise<string>` — wraps the existing `toBase64()` helper and prefixes `data:${file.type};base64,`.
- `app-card.tsx`:
  - Add optional props `canEdit?: boolean` and `onCoverChange?: (card: IAppCard, file: File) => void`. The edit action renders only when both are provided.
  - Render a button `.app-card-cover-edit` absolutely positioned at the top-right of `.app-card-cover-wrap`, with a pencil/image icon and an accessible label from `landing.card.editCover`. Its click opens a hidden `<input type="file" accept="image/png,image/jpeg,image/gif,image/webp">`.
  - On file selection, validate via the helper and call `onCoverChange(card, file)`. Show the validation error via an i18n-backed message; do not modify the card state locally.
  - Keep `alt=""` on the decorative cover image.
- `widget-mode.tsx` / `app-card-grid.tsx` / `landing.tsx`:
  - Thread `canEdit` and `handleCoverChange(card, file)` from `landing.tsx` through `WidgetBoard` → `widget-mode.tsx` → `AppCardGrid` → `AppCardGridItem` → `AppCard`. `canEdit` is the existing `isAdmin` check in `landing.tsx`, matching how Add Service is gated. Cards in read-only widget placements get no edit affordance.
  - `handleCoverChange` converts the file and dispatches the generated `partialUpdateEntity({ id: card.id, coverImageUrl: dataUrl })`. That thunk already refreshes the Redux entities, and the existing `mergeCards` effect then updates local `cards` without reverting on pagination. On failure, show an i18n-backed error alert and leave the card unchanged.
- `admin-app-form.tsx`:
  - Add an optional cover image file input with the same accepted types and cap. On submit, include `coverImageUrl` in the POST body when a file was chosen.
  - Keep all existing fields and validation intact.
- SCSS (`app-card.scss`): style `.app-card-cover-edit` above the existing `::after` scrim (`z-index`), high-contrast translucent background, focus-visible ring. No changes needed in `landing.scss`.
- i18n (`gateway/src/main/webapp/i18n/en/landing.json` only locale): add
  - `landing.card.editCover`, `landing.card.coverUploadError`, `landing.card.coverTooLarge`, `landing.card.coverWrongType`.
  - `landing.admin.fields.coverImage`, plus `landing.admin.errors.coverUploadError`, `coverTooLarge`, `coverWrongType`.
  - Reuse existing error-alert styling; no hardcoded strings.

### Tests

- Vitest:
  - `app-card.spec.tsx`: edit button exists at top-right of cover wrapper only when `canEdit` is true, clicking opens the file input, selecting a valid file calls `onCoverChange`, invalid file shows the i18n error.
  - `admin-app-form.spec.tsx`: selecting a file includes `coverImageUrl` in the POST body; no file keeps the field absent/empty.
  - New `cover-upload.spec.ts`: validates size/type (including SVG rejection) and data URL prefix.
  - Widget-path render test confirms the callback reaches `AppCard` through `WidgetBoard` → `widget-mode.tsx` → `AppCardGrid`.
- Backend:
  - `AppCardSeedIT`: asserts the new Blog/Store default cover URLs.
  - `AppCardResourceIT`: PATCH with a long base64 data URL persists and is returned by GET; an over-long value is rejected now that PATCH has `@Valid`; existing auth tests unchanged.
  - Integration tests exercise the Liquibase column-widening (including rollback after clearing values) and seed changelogs.

### Verification

- `npm run webapp:test --workspace gateway`
- `npm run backend:unit:test --workspace gateway` (requires Docker for Testcontainers)
- `npm run prettier:check` from the repo root
- Manual check: Blog/Store cards show their new defaults; Add Service and card-edit upload flows persist after reload.

## Decisions settled during builder check

- The edit affordance is admin-only, matching the existing Add Service gating in `landing.tsx`.
- The callback is threaded through the real render chain: `landing.tsx` → `WidgetBoard` → `widget-mode.tsx` → `AppCardGrid` → `AppCard`.
- PATCH gains `@Valid` so the new `@Size` limit is actually enforced on the card-edit path.
- Persistence uses the generated `partialUpdateEntity` thunk so pagination cannot revert an edited cover.
- The Liquibase rollback clears image URLs before shrinking the column.
- Uploads are limited to PNG/JPEG/GIF/WebP; SVG is not accepted as an upload.

## Risks and mitigations

- **Large payloads:** cap at 1 MB binary (≈1.4 MB base64), raise codec limit to 4 MB, and add entity `@Size`.
- **CSP:** already allows `data:` in `img-src`; verify during implementation.
- **DB row growth:** accepted trade-off for this small catalog; documented non-goal is no image transformation.
- **Seed tests:** must be updated together with the seed changelog so CI does not fail on stale null assertions.
