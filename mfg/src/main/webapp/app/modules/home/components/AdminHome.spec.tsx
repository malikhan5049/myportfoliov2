import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter } from 'react-router';
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import arLyHome from '../../../../i18n/ar-ly/home.json';
import arLyLanding from '../../../../i18n/ar-ly/landing.json';
import enHome from '../../../../i18n/en/home.json';
import enLanding from '../../../../i18n/en/landing.json';
import { ADMIN_GROUP_DEFINITIONS, buildAdminGroups, entityDescriptionKey } from '../admin-catalog';
import { AdminHome } from './AdminHome';

const homeDir = path.dirname(fileURLToPath(import.meta.url));

/** Reads the generated entity menu and returns the mfg entity route paths, in generated menu order. */
const readEntityMenuPaths = (): string[] => {
  const source = fs.readFileSync(path.resolve(homeDir, '../../../entities/menu.tsx'), 'utf8');
  return [...source.matchAll(/to="(\/mfg\/[^"]+)"/g)].map(match => match[1]);
};

const resolveKey = (translations: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((node, segment) => (node as Record<string, unknown> | undefined)?.[segment], translations);

describe('AdminHome', () => {
  beforeEach(() => {
    TranslatorContext.registerTranslations('en', enHome);
    TranslatorContext.registerTranslations('en', enLanding);
    TranslatorContext.registerTranslations('ar-ly', arLyHome);
    TranslatorContext.registerTranslations('ar-ly', arLyLanding);
    TranslatorContext.setLocale('en');
  });

  afterEach(() => {
    cleanup();
    TranslatorContext.setLocale('en');
  });

  const renderAdminHome = () =>
    render(
      <MemoryRouter>
        <AdminHome />
      </MemoryRouter>,
    );

  it('renders the admin hero, badge and public browse link', () => {
    renderAdminHome();

    expect(screen.getByTestId('admin-home')).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1, name: 'Operations overview' })).toBeTruthy();
    expect(screen.getByText('Admin')).toBeTruthy();
    const browseLink = document.querySelector('[data-cy="admin-view-browse"]') as HTMLAnchorElement;
    expect(browseLink).not.toBeNull();
    expect(browseLink.textContent).toContain('View public browse');
    expect(browseLink.getAttribute('href')).toMatch(/\/browse$/);
  });

  it('renders the four entity groups and a shortcut description', () => {
    renderAdminHome();

    expect(screen.getAllByRole('heading', { level: 2 }).map(heading => heading.textContent)).toEqual([
      'Catalogue',
      'Offers & rules',
      'User finance',
      'Signals',
    ]);
    expect(screen.getByText('Card networks, tiers and issuers')).toBeTruthy();
  });

  it('renders the operations reference cards', () => {
    renderAdminHome();

    expect(screen.getByRole('heading', { level: 3, name: 'Offer import' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Dataset tiers' })).toBeTruthy();
    expect(screen.getByText('POST /api/admin/offers/import')).toBeTruthy();
    expect(screen.getByText('CORE')).toBeTruthy();
    expect(screen.getByText('BACKGROUND')).toBeTruthy();
  });

  it('renders every generated entity route exactly once as an admin shortcut', () => {
    const generatedPaths = readEntityMenuPaths();
    expect(generatedPaths).toHaveLength(15);

    const groups = buildAdminGroups();
    expect(groups.map(group => group.id)).toEqual(['catalogue', 'offers', 'finance', 'signals']);
    const flattened = groups.flatMap(group => group.links);
    expect(flattened).toHaveLength(15);
    expect(flattened.some(link => link.id === 'browse')).toBe(false);
    expect(new Set(flattened.map(link => link.to))).toEqual(new Set(generatedPaths));
    for (const generatedPath of generatedPaths) {
      expect(flattened.filter(link => link.to === generatedPath)).toHaveLength(1);
    }

    renderAdminHome();
    const renderedPaths = [...document.querySelectorAll('.mfg-home-tile')].map(tile => tile.getAttribute('href'));
    expect(renderedPaths).toHaveLength(15);
    expect(new Set(renderedPaths)).toEqual(new Set(generatedPaths));
    for (const generatedPath of generatedPaths) {
      expect(renderedPaths.filter(renderedPath => renderedPath === generatedPath)).toHaveLength(1);
    }
  });

  it('uses unique entity description keys for all fifteen entities', () => {
    const entityKeys = buildAdminGroups()
      .flatMap(group => group.links)
      .map(link => entityDescriptionKey(link.id));

    expect(entityKeys).toHaveLength(15);
    expect(new Set(entityKeys).size).toBe(15);
    for (const key of entityKeys) {
      expect(key).toMatch(/^home\.admin\.entities\.[a-z][a-zA-Z]+$/);
    }
  });

  it('resolves every admin home key in english and arabic and every shortcut label in both landing locales', () => {
    const groupKeys = ADMIN_GROUP_DEFINITIONS.map(definition => definition.titleKey);
    const entityKeys = buildAdminGroups()
      .flatMap(group => group.links)
      .map(link => entityDescriptionKey(link.id));
    const staticKeys = [
      'home.admin.badge',
      'home.admin.title',
      'home.admin.subtitle',
      'home.admin.viewPublicBrowse',
      'home.admin.import.title',
      'home.admin.import.body',
      'home.admin.tiers.title',
      'home.admin.tiers.core',
      'home.admin.tiers.background',
    ];
    const usedHomeKeys = [...new Set([...staticKeys, ...groupKeys, ...entityKeys])];

    expect(usedHomeKeys).toHaveLength(28);
    for (const key of usedHomeKeys) {
      const enValue = resolveKey(enHome, key);
      const arValue = resolveKey(arLyHome, key);
      expect(typeof enValue, `${key} is missing from i18n/en/home.json`).toBe('string');
      expect((enValue as string).length, `${key} is empty in i18n/en/home.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/home.json`).toBe('string');
      expect(arValue, `${key} is not translated in i18n/ar-ly/home.json`).not.toBe(enValue);
    }

    const shortcuts = buildAdminGroups().flatMap(group => group.links);
    expect(shortcuts).toHaveLength(15);
    for (const link of shortcuts) {
      expect(typeof resolveKey(enLanding, link.labelKey), `${link.labelKey} is missing from i18n/en/landing.json`).toBe('string');
      expect(typeof resolveKey(arLyLanding, link.labelKey), `${link.labelKey} is missing from i18n/ar-ly/landing.json`).toBe('string');
    }
  });

  it('renders the arabic translations when the locale is ar-ly', () => {
    TranslatorContext.setLocale('ar-ly');
    renderAdminHome();

    expect(screen.getByRole('heading', { level: 1, name: arLyHome.home.admin.title })).toBeTruthy();
    expect(screen.getByText(arLyHome.home.admin.badge)).toBeTruthy();
    expect(screen.getByText(arLyLanding.mfgLanding.menu.cardProduct)).toBeTruthy();
  });
});
