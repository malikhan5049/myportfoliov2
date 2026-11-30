# Admin app form — dropdowns and example hints

Date: 2026-11-30
Size: small change

## Intent and why

The admin “add external app” form on the gateway landing page currently presents Classification, Developer, Tags, and Menu links as bare text inputs. Review feedback wants the form to guide the admin: reuse known values where they exist, and show example text in the same dimmed style as the Target URL placeholder.

## Goals

- Classification becomes a select of distinct values already present on loaded app cards, with an explicit “Add new…” option that reveals a text input for a new value.
- Developer becomes a select populated from `GET /api/users`, saving the selected user's `login` into the existing `developerName` field.
- Menu links and Tags gain dimmed example placeholders, matching the Target URL pattern.
- Every new UI string gets an i18n key in `landing.json`.

## Non-goals

- No Classification entity, Liquibase change, API change, or `AppCard` model change.
- No new npm dependencies (no react-select/Headless UI/Radix).
- No restyle of the modal and no changes to the generated `app-card-update.tsx` CRUD form.
- No change to what “Setup minutes” means: it stays an optional integer representing estimated integration time, rendered as “N min setup” on the card.

## Constraints

- Existing data is free-form: classifications are distinct strings on loaded `AppCard` records; the settings drawer already derives its chips this way.
- `getUsers` already exists in the user-management reducer but is unused by any UI. The endpoint is admin-only, which matches this admin-only form.
- The form uses `react-bootstrap` Modal and `react-jhipster` `ValidatedField` / `ValidatedForm`; the only existing select pattern is a native `<select className="form-select">` in `settings-drawer.tsx`.
- This worktree already contains unrelated user modifications; keep edits strictly to the files below.

## Approaches considered

1. **Native selects + “Add new…” (chosen)** — literal match to the request, uses data already available, no backend or schema work. Costs a little custom state for the reveal behavior.
2. **Datalist inputs** — least code, but “add new” is implicit (typing an unknown value) rather than a visible option.
3. **Master-data entities** — a generated Classification entity/API plus a managed user picker. Most complete, but requires generation, Liquibase, and broader tests; disproportionate for this form.

## Decided design

- In `gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx`:
  - Derive classification options from distinct, non-empty `classification` values in the loaded app cards, deduped and sorted. Render a native select with those values plus an “Add new…” sentinel. Choosing it clears the field and reveals a text input bound to the same `classification` field; required validation still applies.
  - On modal open, dispatch the existing `getUsers()` thunk and render a native select of existing users (label from login/display name, value = `login`), with an empty “None” option because the field is optional.
  - Add `placeholder` props to the Menu links and Tags fields using translated example strings. Keep the existing validators, data-cy ids, and submit mapping unchanged.
- In `gateway/src/main/webapp/i18n/en/landing.json`: add keys under `landing.admin.fields` for the two placeholders, the “Add new…” label, and the optional “None” label. Follow the existing `quickLinks.*Placeholder` convention.
- In `gateway/src/test/javascript/cypress/e2e/catalog/catalog.cy.ts`: update the existing classification interaction to choose “Add new…” before typing; add coverage for selecting an existing classification and a developer.

## Left to the builder

- Confirm the exact redux state paths for app-card entities and user-management users, and that `GET /api/users` returns the expected accounts in this setup.
- Pick the concrete example JSON string so it satisfies `isMenuLinksJson`, and a short comma-separated Tags example.
- Implement with tests first, then run the affected frontend tests and formatting check from the repo root.
