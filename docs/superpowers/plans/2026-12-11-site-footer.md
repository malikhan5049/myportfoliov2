# Site Footer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the JHipster footer stub in the gateway shell with a professional footer whose service links are generated from the platform's canonical service list.

**Architecture:** One presentational component (`footer.tsx`) renders a `<footer>` landmark with three parts: a brand block, a `<nav>` whose links come from `MICROSERVICE_ROUTES`, and a legal bar. Copy lives under a collision-proof `gatewayApp.footer` i18n namespace; styling uses only theme tokens so it follows the existing light/dark switcher.

**Tech Stack:** React 19, react-bootstrap, react-router, react-jhipster (`Translate`/`translate`), SCSS imported by the component, Vitest + Testing Library (happy-dom).

**Spec:** `docs/superpowers/specs/2026-12-11-site-footer-design.md`

## Global Constraints

- Scope is the **gateway only**; do not touch `blog/`, `store/`, `orders/`, `payments/`.
- Exact copy: `Muhammad Ali Khan`, `Building and shipping software end to end.`, `Explore`, `All rights reserved`, `© {{ year }} Muhammad Ali Khan`.
- Never name a count of services, never enumerate services in prose, never mention JHipster in user-facing copy.
- Every visible string resolves through an i18n key under `gatewayApp.footer.*` (or the existing `global.*` keys for Home and service labels).
- No literal colours in `footer.scss`; use `var(--bs-*)` / `var(--app-*)` tokens only.
- Service links derive from `MICROSERVICE_ROUTES` in `app/shared/layout/menus/active-service.ts`; a new service must appear with no footer edit.

## Review Focus

- **A service is added or removed.** The footer links must track `MICROSERVICE_ROUTES` with no component or test edit. Pinned in Task 1 by deriving the expected href list from the constant.
- **A microfrontend bundle registers last.** Its flat `footer` string must not blank the footer copy. Pinned in Task 1 by registering `{ footer: 'This is your footer' }` after the gateway bundle.
- **Long tagline or many services on a phone.** Links must wrap and the layout must stack; no nowrap/fixed columns. Ensured by `flex-wrap` + `col-lg` and checked visually in Task 2.
- **Dark theme while the footer is mounted.** Tokens must switch without a reload; a hardcoded hex would freeze one theme. Enforced by the token-only SCSS rule, checked in Task 2.
- **Translation lookup misses a key.** The footer must show the key rather than crash, and the spec must catch a missing key. Covered by rendering under a real `en` bundle in Task 1.

---

### Task 1: Footer component, copy and styles

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/footer/footer.tsx` (full replacement)
- Modify: `gateway/src/main/webapp/app/shared/layout/footer/footer.scss` (full replacement)
- Modify: `gateway/src/main/webapp/i18n/en/global.json` (replace the final `"footer"` flat key with the `gatewayApp` block)
- Test: `gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx` (new)

**Interfaces:**
- Consumes: `MICROSERVICE_ROUTES` (`readonly ('blog'|'store'|'orders'|'payments')[]`) and `MicroserviceName` from `app/shared/layout/menus/active-service`; `BrandIcon` from `app/shared/layout/header/header-components`; `Translate`/`translate` from `react-jhipster`; `NavLink as Link` from `react-router`.
- Produces: default export `Footer`, a component taking no props, rendered by `app/app.tsx:64`. DOM contract: `<footer className="site-footer">`, `a.site-footer-logo`, `nav.site-footer-nav` with `aria-label`, `a.site-footer-link` inside `ul.site-footer-links`, `.site-footer-legal`.

- [ ] **Step 1: Add the i18n block**

In `gateway/src/main/webapp/i18n/en/global.json`, delete the final flat key `"footer": "This is your footer"` and add a sibling top-level object after `"global"`:

```json
"gatewayApp": {
  "footer": {
    "brand": {
      "name": "Muhammad Ali Khan",
      "tagline": "Building and shipping software end to end."
    },
    "nav": {
      "label": "Explore"
    },
    "legal": {
      "copyright": "© {{ year }} Muhammad Ali Khan",
      "rights": "All rights reserved"
    }
  }
}
```

- [ ] **Step 2: Write the failing spec**

Create `gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx`:

```tsx
import { beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';
import { render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

import { MICROSERVICE_ROUTES } from 'app/shared/layout/menus/active-service';
import globalI18n from '../../../../i18n/en/global.json';

import Footer from './footer';

const footerCopy = (globalI18n as any).gatewayApp.footer;

const renderFooter = () =>
  render(
    <MemoryRouter initialEntries={['/']}>
      <Footer />
    </MemoryRouter>,
  );

describe('Footer', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', globalI18n);
  });

  it('renders the footer landmark', () => {
    renderFooter();
    expect(screen.getByRole('contentinfo')).not.toBeNull();
  });

  it('shows the owner name, the tagline and a brand link to the gateway root', () => {
    const { container } = renderFooter();
    expect(screen.getByText(footerCopy.brand.name)).not.toBeNull();
    expect(screen.getByText(footerCopy.brand.tagline)).not.toBeNull();
    expect(container.querySelector('a.site-footer-logo')?.getAttribute('href')).toBe('/');
  });

  it('generates one link per microfrontend service from MICROSERVICE_ROUTES', () => {
    const { container } = renderFooter();
    const hrefs = Array.from(container.querySelectorAll('nav.site-footer-nav a')).map(a => a.getAttribute('href'));
    expect(hrefs).toEqual(['/', ...MICROSERVICE_ROUTES.map(service => `/${service}`)]);
  });

  it('labels the service links with the shared service names', () => {
    renderFooter();
    for (const service of MICROSERVICE_ROUTES) {
      expect(screen.getByRole('link', { name: (globalI18n as any).global.service[service] })).not.toBeNull();
    }
  });

  it('labels the navigation landmark', () => {
    renderFooter();
    expect(screen.getByRole('navigation', { name: footerCopy.nav.label })).not.toBeNull();
  });

  it('renders the copyright with the current year', () => {
    renderFooter();
    expect(screen.getByText(new RegExp(`© ${new Date().getFullYear()} ${footerCopy.brand.name}`))).not.toBeNull();
    expect(screen.getByText(footerCopy.legal.rights)).not.toBeNull();
  });

  it('keeps its copy when a microfrontend registers the legacy flat footer key last', () => {
    TranslatorContext.registerTranslations('en', { footer: 'This is your footer' });
    renderFooter();
    expect(screen.getByText(footerCopy.brand.name)).not.toBeNull();
  });
});
```

- [ ] **Step 3: Run the spec and confirm it fails**

Run from the repo root:
`npm run webapp:test --workspace gateway -- app/shared/layout/footer/footer.spec.tsx`

Expected: FAIL — no `<footer>` landmark, no `nav.site-footer-nav`, missing tagline (the stub renders only the old flat key).

- [ ] **Step 4: Implement the component**

Replace `gateway/src/main/webapp/app/shared/layout/footer/footer.tsx`:

```tsx
import './footer.scss';

import React from 'react';
import { Col, Row } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { NavLink as Link } from 'react-router';

import { MICROSERVICE_ROUTES } from 'app/shared/layout/menus/active-service';
import { BrandIcon } from 'app/shared/layout/header/header-components';

const Footer = () => {
  const year = new Date().getFullYear();

  return (
    <footer className="site-footer">
      <Row className="site-footer-main gy-4">
        <Col xs={12} lg={6}>
          <div className="site-footer-brand">
            <Link to="/" className="site-footer-logo" aria-label={translate('gatewayApp.footer.brand.name')}>
              <BrandIcon />
            </Link>
            <div className="site-footer-identity">
              <p className="site-footer-name">{translate('gatewayApp.footer.brand.name')}</p>
              <p className="site-footer-tagline">{translate('gatewayApp.footer.brand.tagline')}</p>
            </div>
          </div>
        </Col>
        <Col xs={12} lg={6}>
          <nav className="site-footer-nav" aria-label={translate('gatewayApp.footer.nav.label')}>
            <ul className="site-footer-links">
              <li>
                <Link to="/" end className="site-footer-link">
                  <Translate contentKey="global.menu.home">Home</Translate>
                </Link>
              </li>
              {MICROSERVICE_ROUTES.map(service => (
                <li key={service}>
                  <Link to={`/${service}`} className="site-footer-link">
                    <Translate contentKey={`global.service.${service}`}>{service}</Translate>
                  </Link>
                </li>
              ))}
            </ul>
          </nav>
        </Col>
      </Row>
      <div className="site-footer-legal">
        <span className="site-footer-copyright">{translate('gatewayApp.footer.legal.copyright', { year })}</span>
        <span className="site-footer-rights">{translate('gatewayApp.footer.legal.rights')}</span>
      </div>
    </footer>
  );
};

export default Footer;
```

- [ ] **Step 5: Write the styles**

Replace `gateway/src/main/webapp/app/shared/layout/footer/footer.scss`:

```scss
.site-footer {
  margin-top: 1.5rem;
  padding: 1.5rem 0 1rem;
  border-top: 1px solid var(--bs-border-color);
  color: var(--bs-secondary-color);
  font-size: 0.875rem;

  .site-footer-brand {
    display: flex;
    align-items: flex-start;
    gap: 0.75rem;
  }

  .site-footer-logo {
    // Scoped so the shared rail logo sizing does not leak into the footer.
    .brand-icon img {
      width: 2rem;
      height: 2rem;
      object-fit: contain;
    }
  }

  .site-footer-name {
    margin-bottom: 0.125rem;
    color: var(--bs-body-color);
    font-weight: 600;
  }

  .site-footer-tagline {
    margin-bottom: 0;
  }

  .site-footer-nav {
    display: flex;
    justify-content: flex-start;
  }

  .site-footer-links {
    display: flex;
    flex-wrap: wrap;
    gap: 0.25rem 1rem;
    margin: 0;
    padding: 0;
    list-style: none;
  }

  .site-footer-link {
    display: inline-block;
    padding: 0.125rem 0;
    color: var(--bs-secondary-color);
    text-decoration: none;

    &:hover,
    &:focus-visible {
      color: var(--bs-link-hover-color);
      text-decoration: underline;
    }
  }

  .site-footer-legal {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    gap: 0.25rem 1rem;
    margin-top: 1.25rem;
    padding-top: 0.75rem;
    border-top: 1px solid var(--bs-border-color);
  }

  @media (min-width: 992px) {
    .site-footer-nav {
      justify-content: flex-end;
    }
  }
}
```

- [ ] **Step 6: Run the spec and confirm it passes**

Run: `npm run webapp:test --workspace gateway -- app/shared/layout/footer/footer.spec.tsx`

Expected: PASS, 7 tests. If the year assertion fails, `translate(key, { year })` interpolation is unsupported in this `react-jhipster` version — replace the copyright line with `© {year} {translate('gatewayApp.footer.brand.name')}` and drop `legal.copyright`, keeping the same rendered text.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp/app/shared/layout/footer/footer.tsx gateway/src/main/webapp/app/shared/layout/footer/footer.scss gateway/src/main/webapp/app/shared/layout/footer/footer.spec.tsx gateway/src/main/webapp/i18n/en/global.json
git commit -m "feat(gateway): replace footer stub with generated site footer"
```

---

### Task 2: Regression and formatting verification

**Files:**
- Verify only; no source edits expected.

**Interfaces:**
- Consumes: the `Footer` DOM contract from Task 1.
- Produces: a verified branch state.

- [ ] **Step 1: Run the gateway frontend suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS. Watch for specs that assert the old `footer` text (there should be none — the flat key had a single consumer, the footer itself).

- [ ] **Step 2: Check formatting**

Run from the repo root: `npm run prettier:check`
Expected: no files listed. If `footer.*` is listed, run `npm run prettier:format` and re-check.

- [ ] **Step 3: Check the theme and responsive behaviour by eye**

Run `npm run start --workspace gateway` (or the repo's `npm run watch`), then in the browser:
- Toggle Settings → Dark and confirm the footer text, borders and links switch with no hardcoded colour left.
- Narrow the window below 992px and confirm the brand and nav stack and the links wrap instead of overflowing.
- Confirm no copy mentions a service count or the framework.

Expected: both themes legible, nothing overlaps at 320px width.

- [ ] **Step 4: Commit any formatting-only change**

```bash
git add -A gateway/src/main/webapp/app/shared/layout/footer gateway/src/main/webapp/i18n/en/global.json
git commit -m "chore(gateway): format site footer"
```

Only if Step 2 changed files; otherwise skip.
