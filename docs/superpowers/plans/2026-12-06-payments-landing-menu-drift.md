# Payments landing menu drift Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the gateway Payments app card derive its menu links from the `payments` entity menu, and restore the `Payment` entity so the card actually shows one.

**Architecture:** `payments/src/main/webapp/app/landing/menu-links.tsx` imports `../entities/menu.tsx?raw`, parses each generated `<MenuItem … to="…">` + `<Translate contentKey="…">` pair at module load, and exports the result as the remote's `./landing-menu-links` payload. The entity menu stays the single source of truth, so a future `jhipster entity` run appears in the card with no manual edit. The `Payment` entity itself is restored through the entity sub-generator from the schema recovered from `payments/build/`.

**Tech Stack:** React 19, Vite 8 (`?raw` imports), Module Federation (`@module-federation/vite` 1.24.1), Vitest 5, JHipster 9.4.0, Spring WebFlux/R2DBC, PostgreSQL + Liquibase.

**Spec:** `docs/superpowers/specs/2026-12-06-payments-landing-menu-drift-design.md`

## Global Constraints

- Work in the existing worktree `V:\Dev\Projects\myportfoliov2.worktrees\test-payments-microservice`; never create another worktree and never edit the main checkout.
- Pre-existing uncommitted changes belong to the user: `package.json`, `docs/superpowers/retrospectives.md`, `docs/superpowers/retrospectives-archive.md`. Never stage, revert or commit them.
- Entities are added only through the entity sub-generator (`jhipster entity`); never hand-write generated layers.
- Every UI string uses an i18n key; generated keys live in `global.json` / `<app><Entity>.json`.
- `@module-federation/vite` must stay at the root `overrides` value; `npm run verify:deps` must print `DEPS_OK`.
- Windows: use `gradlew.bat` or the repo's npm scripts; run npm from the repo root with `--workspace payments`.
- Do not touch the two "Error loading component" boxes in the gateway entities flyout — out of scope.
- Do not change `blog`, `store`, `orders` or gateway source.

## Review Focus

- A menu entry reformatted by `prettier-ignore` (one-line `<MenuItem>`, `<Translate>` on the next line) must still parse — pinned by the fixture test in Task 2.
- A future non-entity `<MenuItem>` pointing outside `/payments` must be ignored rather than exposed as a card link — pinned by the "ignores non-payments" test in Task 2.
- A fresh service with an empty entity menu must yield `landingMenuLinks = []` and still pass the guard — pinned by the empty-menu test in Task 2.
- The generated menu path carries the client root (`/payments/payment`) while the mounted route does not (`/payment/*`); the guard must normalize both instead of false-failing — pinned by the "normalizes to a mounted route" test in Task 2.
- The generated label key lives in `global.json` (`global.menu.entities.paymentsPayment`), not `landing.json`; the label test must resolve it from the merged bundle — pinned by the "resolves generated label keys" test in Task 2.

---

### Task 1: Restore the `Payment` entity through the sub-generator

**Files:**
- Create: `payments/.jhipster/Payment.json` (generator input; the generator rewrites it in place)
- Generated: `payments/src/main/java/com/okta/developer/payments/domain/Payment.java`, `domain/enumeration/PaymentStatus.java`, `repository/PaymentRepository.java`, `web/rest/PaymentResource.java`, `payments/src/main/resources/config/liquibase/changelog/20261206210000_added_entity_Payment.xml`, `payments/src/main/resources/config/liquibase/fake-data/payment.csv`, `payments/src/main/webapp/app/entities/payments/payment/*`, `payments/src/main/webapp/app/shared/model/payments/payment.model.ts`, `payments/src/main/webapp/app/shared/model/enumerations/payment-status.model.ts`, `payments/src/main/webapp/i18n/en/paymentsPayment.json`, `payments/src/main/webapp/i18n/en/payments-paymentStatus.json`, `payments/src/test/java/com/okta/developer/payments/**`, `payments/src/test/javascript/cypress/e2e/entity/payment.cy.ts`
- Modified by the generator: `payments/.yo-rc.json`, `payments/src/main/resources/config/liquibase/master.xml`, `payments/src/main/webapp/app/entities/menu.tsx`, `payments/src/main/webapp/app/entities/routes.tsx`, `payments/src/main/webapp/app/entities/reducers.ts`, `payments/src/main/webapp/i18n/en/global.json`

**Interfaces:**
- Consumes: nothing.
- Produces: the menu entry `to="/payments/payment"` with `contentKey="global.menu.entities.paymentsPayment"` in `payments/src/main/webapp/app/entities/menu.tsx`; the mounted route `path="/payment/*"` in `entities/routes.tsx`; the label `global.menu.entities.paymentsPayment` in `i18n/en/global.json`.

- [ ] **Step 1: Write the entity config**

Create `payments/.jhipster/Payment.json`:

```json
{
  "annotations": {
    "changelogDate": "20261206210000"
  },
  "applications": ["payments"],
  "clientRootFolder": "payments",
  "databaseType": "sql",
  "entityTableName": "payment",
  "fields": [
    {
      "fieldName": "reference",
      "fieldType": "String",
      "fieldValidateRules": ["required", "maxlength"],
      "fieldValidateRulesMaxlength": 100
    },
    {
      "fieldName": "amount",
      "fieldType": "BigDecimal",
      "fieldValidateRules": ["required"]
    },
    {
      "fieldName": "currency",
      "fieldType": "String",
      "fieldValidateRules": ["required", "maxlength"],
      "fieldValidateRulesMaxlength": 3
    },
    {
      "fieldName": "status",
      "fieldType": "PaymentStatus",
      "fieldValues": "PENDING,COMPLETED,FAILED",
      "fieldValidateRules": ["required"]
    },
    {
      "fieldName": "createdAt",
      "fieldType": "Instant",
      "fieldValidateRules": ["required"]
    }
  ],
  "microserviceName": "payments",
  "name": "Payment",
  "pagination": "infinite-scroll",
  "relationships": [],
  "searchEngine": "no"
}
```

- [ ] **Step 2: Run the entity sub-generator**

Run from `payments/`: `npx --no-install jhipster entity Payment --regenerate --force`

Expected: no interactive prompts, exit 0, and a summary listing the created files. The generator rewrites `payments/.jhipster/Payment.json` with the same values.

- [ ] **Step 3: Verify the generated layers exist**

Run (repo root):

```powershell
$must = @(
  'payments/src/main/java/com/okta/developer/payments/domain/Payment.java',
  'payments/src/main/java/com/okta/developer/payments/domain/enumeration/PaymentStatus.java',
  'payments/src/main/java/com/okta/developer/payments/repository/PaymentRepository.java',
  'payments/src/main/java/com/okta/developer/payments/web/rest/PaymentResource.java',
  'payments/src/main/resources/config/liquibase/changelog/20261206210000_added_entity_Payment.xml',
  'payments/src/main/resources/config/liquibase/fake-data/payment.csv',
  'payments/src/main/webapp/app/entities/payments/payment/payment.tsx',
  'payments/src/main/webapp/app/shared/model/payments/payment.model.ts',
  'payments/src/main/webapp/i18n/en/paymentsPayment.json',
  'payments/src/test/java/com/okta/developer/payments/web/rest/PaymentResourceIT.java',
  'payments/src/test/javascript/cypress/e2e/entity/payment.cy.ts'
)
$must | Where-Object { -not (Test-Path $_) }
```

Expected: no output (all files exist).

- [ ] **Step 4: Verify the wiring**

Run (repo root):

```powershell
Select-String -Path payments/src/main/webapp/app/entities/menu.tsx -Pattern 'to="/payments/payment"'
Select-String -Path payments/src/main/webapp/app/entities/routes.tsx -Pattern 'path="/payment/\*"'
Select-String -Path payments/src/main/resources/config/liquibase/master.xml -Pattern '20261206210000_added_entity_Payment'
Select-String -Path payments/src/main/webapp/i18n/en/global.json -Pattern 'paymentsPayment'
Select-String -Path payments/.yo-rc.json -Pattern '"Payment"'
```

Expected: one match each.

- [ ] **Step 5: Confirm nothing unrelated changed**

Run (repo root): `git status --short`

Expected: the generated entity files as untracked, the six generator-modified files, and the user's pre-existing changes (`package.json`, the two retrospective docs) — nothing else.

- [ ] **Step 6: Commit**

```bash
git add payments/.jhipster payments/src/main payments/src/test payments/.yo-rc.json
git commit -m "feat(payments): restore Payment entity via the entity sub-generator"
```

---

### Task 2: Derive the landing links from the entity menu

**Files:**
- Modify: `payments/src/main/webapp/app/landing/menu-links.tsx`
- Modify: `payments/src/main/webapp/app/typings.d.ts` (add the `vite/client` reference)
- Test: `payments/src/main/webapp/app/landing/menu-links.spec.tsx` (rewrite)

**Interfaces:**
- Consumes: `entities/menu.tsx` source text (Task 1) and `global.menu.entities.paymentsPayment` in `i18n/en/global.json` (Task 1).
- Produces: `export const parseEntityMenuLinks = (source: string): LandingMenuLink[]`; `export const landingMenuLinks: LandingMenuLink[]`; unchanged default export `(): Promise<LandingMenuLink[]>`.

- [ ] **Step 1: Rewrite the spec first (red)**

Replace `payments/src/main/webapp/app/landing/menu-links.spec.tsx` with:

```tsx
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, expectTypeOf, it } from 'vitest';

import globalTranslations from '../../i18n/en/global.json';
import landingTranslations from '../../i18n/en/landing.json';
import menuLinks, { landingMenuLinks, parseEntityMenuLinks, type LandingMenuLink } from './menu-links';

const landingDir = path.dirname(fileURLToPath(import.meta.url));

const readSource = (relativePath: string): string => fs.readFileSync(path.resolve(landingDir, relativePath), 'utf8');

/** Paths the generated entity menu links to, client root included (`/payments/payment`). */
const readEntityMenuPaths = (): string[] =>
  [...readSource('../entities/menu.tsx').matchAll(/to="(\/payments\/[^"]+)"/g)].map(match => match[1]);

/** Paths this remote mounts, without the trailing `*` and without the client root (`/payment`). */
const readMountedRoutePaths = (): string[] =>
  [...readSource('../entities/routes.tsx').matchAll(/<Route\s+path="([^"*]+)"/g)].map(match => match[1].replace(/\/$/, ''));

const withoutClientRoot = (to: string): string => to.replace(/^\/payments/, '');

const resolveLabel = (node: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((current, segment) => (current as Record<string, unknown> | undefined)?.[segment], node);

const MENU_FIXTURE = `
      {/* prettier-ignore */}
      <MenuItem icon="asterisk" to="/payments/payment">
        <Translate contentKey="global.menu.entities.paymentsPayment" />
      </MenuItem>
      <MenuItem icon="asterisk" to="/payments/refund">
        <Translate contentKey="global.menu.entities.paymentsRefund" />
      </MenuItem>
      {/* jhipster-needle-add-entity-to-menu - JHipster will add entities to the menu here */}
`;

describe('parseEntityMenuLinks', () => {
  it('extracts the path and label key of every generated entity menu entry', () => {
    expect(parseEntityMenuLinks(MENU_FIXTURE)).toEqual([
      { id: 'payment', labelKey: 'global.menu.entities.paymentsPayment', to: '/payments/payment' },
      { id: 'refund', labelKey: 'global.menu.entities.paymentsRefund', to: '/payments/refund' },
    ]);
  });

  it('ignores menu entries outside the payments client root', () => {
    const source = '<MenuItem icon="asterisk" to="/admin/docs">\n<Translate contentKey="global.menu.admin.docs" />\n</MenuItem>';

    expect(parseEntityMenuLinks(source)).toEqual([]);
  });

  it('returns no links for an empty entity menu', () => {
    expect(parseEntityMenuLinks('{/* jhipster-needle-add-entity-to-menu */}')).toEqual([]);
  });
});

describe('payments landing menu links', () => {
  it('derives every link from the generated entity menu', () => {
    expect(landingMenuLinks.map(link => link.to)).toEqual(readEntityMenuPaths());
    expect(landingMenuLinks.length).toBeGreaterThan(0);
  });

  it('keeps every exported link aligned with a route mounted under payments/*', () => {
    const mounted = readMountedRoutePaths();

    for (const link of landingMenuLinks) {
      expect(link.to).toMatch(/^\/payments(\/[^/]+)*$/);
      expect(mounted, `${link.to} has no mounted route`).toContain(withoutClientRoot(link.to));
    }
  });

  it('resolves every label key in the merged english bundle', () => {
    for (const link of landingMenuLinks) {
      expect(link.labelKey).toMatch(/^global\.menu\.entities\./);
      expect(resolveLabel(globalTranslations, link.labelKey), `${link.labelKey} is missing from i18n/en/global.json`).toEqual(
        expect.any(String),
      );
    }
  });

  it('keeps the landing bundle in the paymentsLanding namespace', () => {
    const keys: string[] = [];
    const collect = (node: unknown, prefix = ''): void => {
      if (typeof node !== 'object' || node === null) {
        keys.push(prefix);
        return;
      }
      for (const [key, value] of Object.entries(node as Record<string, unknown>)) {
        collect(value, prefix ? `${prefix}.${key}` : key);
      }
    };
    collect(landingTranslations);

    for (const key of keys) {
      expect(key, `${key} is outside the paymentsLanding namespace`).toMatch(/^paymentsLanding\./);
    }
  });

  it('uses unique link ids', () => {
    expect(new Set(landingMenuLinks.map(link => link.id)).size).toBe(landingMenuLinks.length);
  });

  it('keeps the module contract consumed by the host', async () => {
    expectTypeOf<LandingMenuLink>().toEqualTypeOf<{ id: string; labelKey: string; to: string; icon?: string }>();

    const loaded = menuLinks();
    expect(loaded).toBeInstanceOf(Promise);
    await expect(loaded).resolves.toBe(landingMenuLinks);
  });
});
```

- [ ] **Step 2: Add the `vite/client` reference so `?raw` imports type-check**

Prepend to `payments/src/main/webapp/app/typings.d.ts`:

```ts
/// <reference types="vite/client" />
```

- [ ] **Step 3: Run the spec to verify it fails**

Run from `payments/`: `npx vitest run src/main/webapp/app/landing/menu-links.spec.tsx`

Expected: FAIL — `parseEntityMenuLinks` is not exported.

- [ ] **Step 4: Implement the derivation**

Replace `payments/src/main/webapp/app/landing/menu-links.tsx` with:

```tsx
import { registerTranslations } from 'app/shared/reducers/locale';

import entityMenuSource from '../entities/menu.tsx?raw';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string };

/**
 * Landing menu links of the payments service, rendered by the host service catalog.
 *
 * Derived from the generated entity menu so a `jhipster entity` run shows up in the card with no manual edit.
 * Labels are the generated `global.menu.entities.*` keys, registered through `registerTranslations()` because all
 * microfrontend translations are merged into the translator shared with the host application.
 * A link may only be exported together with a gateway-reachable route (the gateway mounts only this remote's
 * `entities/routes.tsx` under `payments/*`); `menu-links.spec.tsx` guards the drift.
 */
export const parseEntityMenuLinks = (source: string): LandingMenuLink[] =>
  [...source.matchAll(/<MenuItem\b[^>]*\bto="([^"]+)"[^>]*>\s*<Translate\s+contentKey="([^"]+)"/g)]
    .map(([, to, labelKey]) => ({ to, labelKey }))
    .filter(link => link.to.startsWith('/payments/'))
    .map(link => ({ id: link.to.split('/').filter(Boolean).pop() as string, labelKey: link.labelKey, to: link.to }));

export const landingMenuLinks: LandingMenuLink[] = parseEntityMenuLinks(entityMenuSource);

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
```

- [ ] **Step 5: Run the spec to verify it passes**

Run from `payments/`: `npx vitest run src/main/webapp/app/landing/menu-links.spec.tsx`

Expected: PASS, 9 tests.

- [ ] **Step 6: Commit**

```bash
git add payments/src/main/webapp/app/landing payments/src/main/webapp/app/typings.d.ts
git commit -m "feat(payments): derive landing menu links from the entity menu"
```

---

### Task 3: Update the docs that claim payments has no entities

**Files:**
- Modify: `payments/AGENTS.md` (Role line)
- Modify: `AGENTS.md` (architecture table, `payments` Entities column)
- Modify: `README.md` (architecture table, if it carries an Entities column)

**Interfaces:**
- Consumes: nothing.
- Produces: docs consistent with the restored entity.

- [ ] **Step 1: Update `payments/AGENTS.md`**

Change "Owns the payment domain (no entities generated yet)." to "Owns the payment domain (`Payment`)."

- [ ] **Step 2: Update the root `AGENTS.md` table**

Change the `payments` row's Entities cell from `—` to `Payment`.

- [ ] **Step 3: Update `README.md`**

Run: `Select-String -Path README.md -Pattern 'payments'`

If the architecture table has an Entities column, set the `payments` row to `Payment`; otherwise leave it unchanged.

- [ ] **Step 4: Commit**

```bash
git add payments/AGENTS.md AGENTS.md README.md
git commit -m "docs: payments now owns the Payment entity"
```

---

### Task 4: Verify the whole change and refresh the dev environment

**Files:** none (verification only).

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces: a running payments remote whose card menu lists `Payment`.

- [ ] **Step 1: Reset the payments dev schema**

Stop the running payments app first, then:

```powershell
docker exec payments-postgresql-1 psql -U payments -d payments -c "drop schema public cascade; create schema public;"
```

Expected: `DROP SCHEMA` and `CREATE SCHEMA`.

- [ ] **Step 2: Remove stale build output**

Run from `payments/`: `.\gradlew.bat clean`

Expected: `BUILD SUCCESSFUL`. This removes the orphaned `Payment.class` and the copied `20261206120000_*` changelog.

- [ ] **Step 3: Run the backend suites**

Run: `npm run backend:unit:test --workspace payments`

Expected: `BUILD SUCCESSFUL`; the Liquibase changelog applies from an empty schema.

- [ ] **Step 4: Run the frontend suites and the federation build**

Run: `npm run webapp:test --workspace payments`

Expected: all tests pass, including the 9 in `menu-links.spec.tsx`.

Run: `npm run build --workspace payments`

Expected: Vite build succeeds (proves the `?raw` import resolves).

- [ ] **Step 5: Run the gateway wiring guard and formatting**

Run: `npm run webapp:test --workspace gateway`

Expected: pass, including `microfrontend-wiring.spec.ts`.

Run: `npm run prettier:check --workspace payments`

Expected: no formatting errors.

- [ ] **Step 6: Restart payments and check the card**

Start payments (`npm run watch --workspace payments`). Then open the gateway landing page and the Payments card menu.

Expected: the menu lists **Payment**, and clicking it opens `/payments/payment`. No console errors from the `payments/landing-menu-links` or `payments/entities-menu` remotes.

- [ ] **Step 7: Report the diff**

Run (repo root): `git status --short` and `git log --oneline -4`

Expected: only the three task commits plus the user's pre-existing changes.

---

## Self-Review

- **Spec coverage:** restoration (§0) → Task 1; `?raw` derivation (§1) → Task 2; `vite/client` (§2) → Task 2 Step 2; guard rewrite (§3) → Task 2 Step 1; no gateway change (§4) → Task 4 Step 5; verification list → Task 4; docs consistency → Task 3.
- **Step scan:** each step is a single action with a checkable result; test code is given for Task 2 because the assertions are the contract; no step is a content-free "handle edge cases".
- **Type consistency:** `parseEntityMenuLinks(source: string): LandingMenuLink[]`, `landingMenuLinks: LandingMenuLink[]`, and the unchanged default export are used identically in the spec and the implementation.
- **Review Focus:** all five lines have a named test in Task 2.
- **Proportion:** the plan is shorter than the spec plus generated output; the only full bodies are the spec rewrite and the ~10-line parser.
