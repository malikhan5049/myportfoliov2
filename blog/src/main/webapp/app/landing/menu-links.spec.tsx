import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

import landingTranslations from '../../i18n/en/landing.json';
import menuLinks from './menu-links';

const landingDir = path.dirname(fileURLToPath(import.meta.url));

/**
 * Reads the generated entity menu and returns the route paths of the blog entities, in menu order.
 * The entity menu is the generated source of truth, so a newly generated entity shows up here first.
 */
const readEntityMenuPaths = (): string[] => {
  const source = fs.readFileSync(path.resolve(landingDir, '../entities/menu.tsx'), 'utf8');
  return [...source.matchAll(/to="(\/blog\/[^"]+)"/g)].map(match => match[1]);
};

const resolveLabel = (labelKey: string): unknown =>
  labelKey.split('.').reduce<unknown>((node, segment) => (node as Record<string, unknown> | undefined)?.[segment], landingTranslations);

describe('blog landing menu links', () => {
  it('exposes every generated blog entity route, in entity menu order', async () => {
    const entityPaths = readEntityMenuPaths();
    expect(entityPaths).toEqual(['/blog/blog', '/blog/post', '/blog/tag']);

    const links = await menuLinks();
    expect(links.map(link => link.to)).toEqual(entityPaths);
  });

  it('namespaces every label key under blogLanding.menu', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(link.labelKey).toMatch(/^blogLanding\.menu\./);
    }
  });

  it('resolves every label key in the english landing translations', async () => {
    const links = await menuLinks();

    for (const link of links) {
      expect(resolveLabel(link.labelKey), `${link.labelKey} is missing from i18n/en/landing.json`).toBeTruthy();
    }
  });

  it('uses unique link ids', async () => {
    const links = await menuLinks();

    expect(new Set(links.map(link => link.id)).size).toBe(links.length);
  });
});
