import React from 'react';
import { beforeEach, describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import dayjs from 'dayjs';

import type { IAppCard } from 'app/shared/model/app-card.model';

import RecentlyAddedWidget from './recently-added';

const translations = {
  'landing.card.addedOn': 'Added {{ date }}',
  'landing.widget.recentlyAddedEmpty': 'No services yet',
};

const placement = { id: 'recently-1', kind: 'recentlyAdded' as const, size: 'small' as const, slot: 0 };

const card = (overrides: Partial<IAppCard>): IAppCard => ({
  id: 1,
  title: 'Service',
  addedDate: dayjs('2026-01-01'),
  ...overrides,
});

const renderWidget = (cards: IAppCard[]) =>
  render(
    <MemoryRouter>
      <RecentlyAddedWidget placement={placement} cards={cards} />
    </MemoryRouter>,
  );

describe('RecentlyAddedWidget', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
  });

  it('navigates internal services in-app instead of opening a new tab', () => {
    renderWidget([card({ id: 1, title: 'Blog', internal: true, targetUrl: '/blog' })]);

    const link = screen.getByRole('link', { name: 'Blog' });
    expect(link.getAttribute('href')).toBe('/blog');
    expect(link.getAttribute('target')).toBeNull();
  });

  it('opens external services in a new tab with their absolute url', () => {
    renderWidget([card({ id: 2, title: 'Docs', internal: false, targetUrl: 'https://example.com/docs' })]);

    const link = screen.getByRole('link', { name: 'Docs' });
    expect(link.getAttribute('href')).toBe('https://example.com/docs');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toContain('noopener');
  });

  it('resolves a relative external target against the gateway origin', () => {
    renderWidget([card({ id: 3, title: 'Legacy', internal: false, targetUrl: '/legacy' })]);

    expect(screen.getByRole('link', { name: 'Legacy' }).getAttribute('href')).toBe(`${window.location.origin}/legacy`);
  });
});
