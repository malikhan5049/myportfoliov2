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
  [...readSource('../entities/routes.tsx').matchAll(/<Route\s+path="([^"]+)"/g)]
    .map(match => match[1].replace(/\*$/, '').replace(/\/$/, ''))
    .filter(Boolean);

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

      const label = resolveLabel(landingTranslations, key);
      expect(typeof label, `${key} does not resolve to a string`).toBe('string');
      expect(label, `${key} resolves to an empty string`).not.toBe('');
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
