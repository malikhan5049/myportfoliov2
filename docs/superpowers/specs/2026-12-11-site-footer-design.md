# Site Footer — Design

**Date:** 2026-12-11
**Status:** Approved
**Scope:** `gateway` only (the shell renders the footer site-wide)

## Intent

`gateway/src/main/webapp/app/shared/layout/footer/footer.tsx` is the untouched
JHipster scaffold: a `Row`/`Col` with one paragraph whose text comes from the
flat i18n key `footer` ("This is your footer"). Replace it with a professional
site footer that identifies the owner, links to the services, and carries the
copyright — without going stale as the platform grows.

## Goals

- A `<footer>` landmark with three parts: brand, service navigation, copyright.
- Service navigation is **generated** from `MICROSERVICE_ROUTES`, so a new
  microfrontend appears in the footer with no footer edit.
- Correct in both themes through the app's existing tokens; no hardcoded colour.
- All copy through i18n keys; no hardcoded strings.
- Covered by a Vitest + Testing Library spec.

## Non-goals

- No footer in `blog`, `store`, `orders` or `payments`. They mount their own copy
  only when run standalone, and this change is scoped to what visitors see.
- No social links, newsletter form, legal page, or admin-configurable footer
  content. None exist to link to today.

## Anti-goals

- Any sentence naming a count of services ("five services") or listing services
  in prose: both lie as soon as a service is added or removed.
- Mentioning the framework (JHipster) in user-facing copy.
- Fixed-width columns or nowrap link rows that break when the service list
  grows or shrinks.
- Hardcoded colours that ignore `data-bs-theme`.

## Constraints

- Mono repo rules: i18n for every string; SCSS imported by the component;
  Vitest for unit tests; no direct pushes to `main`.
- Only `gateway/src/main/webapp/i18n/en/` exists, so one translation file.
- The footer renders inside `.app-container` → `.view-container` in `app.tsx`,
  outside `AppShell`, and within `ServiceScopeProvider` + `BrowserRouter`.
- `MICROSERVICE_ROUTES` (`readonly MicroserviceName[]`) is the canonical list;
  labels already exist at `global.service.<name>`; each link path is `/<name>`.

## Approaches considered

1. **Hand-written link list and descriptive copy** ("Portfolio across five
   microfrontend services", Home · Blog · Store · Orders · Payments).
   Rejected on user review: not scalable — every new service means editing the
   footer, and the count in the copy becomes wrong.
2. **Generate the nav from `MICROSERVICE_ROUTES` and drop the prose tagline
   claim.** Chosen: one data source, labels reused from `global.service.*`,
   link rows wrap, and the copy makes no promise about how many services exist.
3. **Admin-editable footer content stored as an entity.** Rejected: a database
   entity, migration, admin UI and fallback state for a three-line footer is far
   beyond the need (YAGNI).

## Decisions

- Structure: `<footer className="site-footer">` containing a Bootstrap row
  (brand `col-lg-6`, nav `col-lg-6`), then a top-bordered bottom bar with the
  copyright. Nav stacks left-aligned on small screens and right-aligned on
  large ones.
- Brand block: `BrandIcon` (existing, from `header-components.tsx`) linking to
  `/`, the full name **Muhammad Ali Khan**, and the tagline
  "Building and shipping software end to end." The logo mark stays `MAK`; the
  name is spelled out beside it.
- Nav: `Home` plus one entry per `MICROSERVICE_ROUTES` element, rendered as a
  `<ul>` of `NavLink`s; path `/${service}`, label via
  `<Translate contentKey={\`global.service.${service}\`}>`.
- Copyright: `© <current year> Muhammad Ali Khan` and `All rights reserved`,
  year computed at render (`new Date().getFullYear()`) so it never goes stale.
- i18n: the flat `footer` key is removed and the copy lives under
  **`gatewayApp.footer`** — `brand.name`, `brand.tagline`, `nav.label`,
  `legal.copyright` (with `{{ year }}` interpolation) and `legal.rights`.
  The namespace is deliberate: all four microfrontend bundles define a flat
  `footer` string, and react-jhipster merges bundles with `lodash/merge` so the
  last one registered wins (same trap the header documents for `global.title`).
  A nested `footer.*` object would be replaced by a string when a remote loads;
  `gatewayApp` is unique to the gateway bundle. A spec registers the legacy flat
  key after the gateway bundle and asserts the copy still resolves.
- Styling: top border `var(--bs-border-color)`, muted text
  `var(--bs-secondary-color)`, background transparent; link hover uses
  `var(--bs-link-hover-color)`. No literal colours. `footer.scss` loses the
  meaningless `height: 50px`.
- Tests: `footer.spec.tsx` asserts the landmark, that the service link count is
  `MICROSERVICE_ROUTES.length + 1`, each href, the translated labels as
  registered in the test, and that the rendered year is the current year. The
  count assertion is what forces a future service to surface.
- Copy in `footer.*` keys is authored here so no user-facing string is invented
  inside a component.

## Left to the builder

- Exact Bootstrap classes beyond `col-lg-*`, and SCSS values for spacing.
- Whether the brand block uses `NavbarBrand` or a plain anchor (either is fine;
  a plain `<a href>` keeps it out of the navbar's react-bootstrap semantics).
- Test helper shape for translations, following `header.spec.tsx`.
