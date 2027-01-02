import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

import arLyLandingTranslations from '../../i18n/ar-ly/landing.json';
import enLandingTranslations from '../../i18n/en/landing.json';
import menuLinks from './menu-links';

const landingDir = path.dirname(fileURLToPath(import.meta.url));

/**
 * Reads the generated entity menu and returns the route paths of the mfg entities, in menu order.
 * The entity menu is the generated source of truth, so a newly generated entity shows up here first.
 */
const readEntityMenuPaths = (): string[] => {
  const source = fs.readFileSync(path.resolve(landingDir, '../entities/menu.tsx'), 'utf8');
  return [...source.matchAll(/to="(\/mfg\/[^"]+)"/g)].map(match => match[1]);
};

const resolveLabel = (translations: unknown, labelKey: string): unknown =>
  labelKey.split('.').reduce<unknown>((node, segment) => (node as Record<string, unknown> | undefined)?.[segment], translations);

describe('mfg landing menu links', () => {
  it('starts with the public browse, calendar, plan and favourites links, without an authority restriction', async () => {
    const links = await menuLinks();

    expect(links[0]).toEqual({ id: 'browse', labelKey: 'mfgLanding.menu.browse', to: '/mfg/browse' });
    expect(links[0].authorities).toBeUndefined();
    expect(links[1]).toEqual({ id: 'calendar', labelKey: 'mfgLanding.menu.calendar', to: '/mfg/calendar' });
    expect(links[1].authorities).toBeUndefined();
    expect(links[2]).toEqual({ id: 'plan', labelKey: 'mfgLanding.menu.plan', to: '/mfg/plan' });
    expect(links[2].authorities).toBeUndefined();
    expect(links[3]).toEqual({ id: 'favourites', labelKey: 'mfgLanding.menu.favourites', to: '/mfg/favourites' });
    expect(links[3].authorities).toBeUndefined();
  });

  it('exposes every generated mfg entity route after the public links, in entity menu order', async () => {
    const entityPaths = readEntityMenuPaths();
    expect(entityPaths.length).toBeGreaterThan(0);

    const links = await menuLinks();
    expect(links.slice(4).map(link => link.to)).toEqual(entityPaths);
  });

  it('restricts every entity link to admins', async () => {
    const links = await menuLinks();

    expect(links.length).toBeGreaterThan(4);
    for (const link of links.slice(4)) {
      expect(link.authorities).toEqual(['ROLE_ADMIN']);
    }
  });

  it('namespaces every label key under mfgLanding.menu', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(link.labelKey).toMatch(/^mfgLanding\.menu\./);
    }
  });

  it('resolves every label key in the english landing translations', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(resolveLabel(enLandingTranslations, link.labelKey), `${link.labelKey} is missing from i18n/en/landing.json`).toBeTruthy();
    }
  });

  it('resolves every label key in the arabic landing translations', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(resolveLabel(arLyLandingTranslations, link.labelKey), `${link.labelKey} is missing from i18n/ar-ly/landing.json`).toBeTruthy();
    }
  });

  it('uses unique link ids', async () => {
    const links = await menuLinks();

    expect(new Set(links.map(link => link.id)).size).toBe(links.length);
  });
});
