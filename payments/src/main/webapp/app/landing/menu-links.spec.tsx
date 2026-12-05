import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, expectTypeOf, it } from 'vitest';

import landingTranslations from '../../i18n/en/landing.json';
import menuLinks, { landingMenuLinks, type LandingMenuLink } from './menu-links';

const landingDir = path.dirname(fileURLToPath(import.meta.url));

const readSource = (relativePath: string): string => fs.readFileSync(path.resolve(landingDir, relativePath), 'utf8');

/**
 * Reads the generated entity menu and returns the route paths of the payments entities.
 * Payments has no entities, so this list must stay empty; a link to a generated entity route
 * without a matching entity is exactly the drift this guard catches.
 */
const readEntityMenuPaths = (): string[] =>
  [...readSource('../entities/menu.tsx').matchAll(/to="(\/payments\/[^"]+)"/g)].map(match => match[1]);

/**
 * Reads the route paths mounted by this remote's `entities/routes.tsx`, ignoring the trailing `*` not-found route.
 * The gateway mounts only that module under `payments/*`: every landing link must have a matching route here,
 * otherwise it 404s through the gateway.
 */
const readMountedRoutePaths = (): string[] =>
  [...readSource('../entities/routes.tsx').matchAll(/<Route\s+path="([^"*]+)"/g)].map(match => match[1]);

/** Route paths a landing link may safely point at through the gateway. */
const readGatewayReachablePaths = (): string[] => [...readMountedRoutePaths(), ...readEntityMenuPaths()];

/** Every leaf translation key of the merged landing bundle, dot-separated (for example `paymentsLanding.menu.dashboard`). */
const readTranslationKeys = (node: unknown, prefix = ''): string[] => {
  if (typeof node !== 'object' || node === null) {
    return [prefix];
  }
  const entries = Object.entries(node as Record<string, unknown>);
  return entries.flatMap(([key, value]) => readTranslationKeys(value, prefix ? `${prefix}.${key}` : key));
};

const resolveLabel = (labelKey: string): unknown =>
  labelKey.split('.').reduce<unknown>((node, segment) => (node as Record<string, unknown> | undefined)?.[segment], landingTranslations);

describe('payments landing menu links', () => {
  it('exposes no links while payments has no gateway-reachable route', async () => {
    // The service shell and `/admin` only exist in the standalone webapp (port 9004), which the gateway never serves.
    expect(readEntityMenuPaths()).toEqual([]);
    expect(readMountedRoutePaths()).toEqual([]);

    const links = await menuLinks();
    expect(links).toEqual([]);
  });

  it('keeps every exported link aligned with a route mounted under payments/*', async () => {
    const links = await menuLinks();

    // Drift guard: generating an entity registers routes, so this fails until the matching links are added back.
    expect(links.map(link => link.to)).toEqual(readGatewayReachablePaths());

    for (const link of links) {
      expect(link.to).toMatch(/^\/payments(\/[^/]+)*$/);
    }
  });

  it('namespaces every label key under paymentsLanding', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(link.labelKey).toMatch(/^paymentsLanding\.menu\./);
    }

    // Non-vacuous even with no links: the merged bundle must stay in the payments namespace to avoid clashing with the host.
    for (const key of readTranslationKeys(landingTranslations)) {
      expect(key, `${key} is outside the paymentsLanding namespace`).toMatch(/^paymentsLanding\./);
    }
  });

  it('resolves every label key in the english landing translations', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(resolveLabel(link.labelKey), `${link.labelKey} is missing from i18n/en/landing.json`).toBeTruthy();
    }

    for (const key of readTranslationKeys(landingTranslations)) {
      expect(resolveLabel(key), `${key} does not resolve to a string`).toEqual(expect.any(String));
      expect(resolveLabel(key), `${key} is empty`).not.toBe('');
    }
  });

  it('uses unique link ids', async () => {
    const links = await menuLinks();

    expect(new Set(links.map(link => link.id)).size).toBe(links.length);
  });

  it('keeps the module contract consumed by the host', async () => {
    // The type must stay exported for the host's catalog and the generated entity menu, which import it.
    expectTypeOf<LandingMenuLink>().toEqualTypeOf<{ id: string; labelKey: string; to: string; icon?: string }>();

    // The default export stays an async loader resolving to the very array the host registers.
    const loaded = menuLinks();
    expect(loaded).toBeInstanceOf(Promise);
    await expect(loaded).resolves.toBe(landingMenuLinks);
  });
});
