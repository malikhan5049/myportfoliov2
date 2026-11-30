import React from 'react';
import { beforeEach, describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';
import dayjs from 'dayjs';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { AppCard, DEFAULT_AVATAR_SRC, DEFAULT_COVER_SRC } from './app-card';

const translations = {
  'landing.card.internal': 'Internal',
  'landing.card.external': 'External',
  'landing.card.open': 'Open service',
  'landing.card.setupTime': '{{ minutes }} min setup',
  'landing.card.addedOn': 'Added {{ date }}',
  'landing.card.tags': 'Tags',
  'landing.card.noTags': 'No tags',
};

const baseCard: IAppCard = {
  id: 1,
  title: 'Blog',
  tags: 'java, spring, graal',
  classification: 'productivity',
  developerName: 'Ada',
  addedDate: dayjs('2026-01-15'),
  setupMinutes: 3,
};

const renderCard = (card: IAppCard) => render(<AppCard card={card} />);

const linkAttributes = (container: HTMLElement) => {
  const titleLink = container.querySelector('.app-card-title-link') as HTMLAnchorElement | null;
  const openLink = container.querySelector('.app-card-open') as HTMLAnchorElement | null;
  expect(titleLink).not.toBeNull();
  expect(openLink).not.toBeNull();
  return { titleLink: titleLink!, openLink: openLink! };
};

describe('AppCard', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
  });

  it('links internal cards to the gateway route in a new tab', () => {
    const { container } = renderCard({ ...baseCard, internal: true, targetUrl: '/blog' });
    const { titleLink, openLink } = linkAttributes(container);

    for (const link of [titleLink, openLink]) {
      expect(link.getAttribute('href')).toBe('/blog');
      expect(link.getAttribute('target')).toBe('_blank');
      expect(link.getAttribute('rel')).toBeNull();
    }

    expect(screen.getByText('Internal')).toBeTruthy();
    expect(screen.getByText('Open service')).toBeTruthy();
  });

  it('uses the absolute external url with a safe rel and no gateway prefix', () => {
    const url = 'https://github.com/example/repo';
    const { container } = renderCard({ ...baseCard, internal: false, targetUrl: url });
    const { titleLink, openLink } = linkAttributes(container);

    for (const link of [titleLink, openLink]) {
      expect(link.getAttribute('href')).toBe(url);
      expect(link.getAttribute('target')).toBe('_blank');
      expect(link.getAttribute('rel')).toContain('noopener');
      expect(link.getAttribute('rel')).toContain('noreferrer');
      expect(link.getAttribute('href')).not.toMatch(/^\/(blog|store|gateway)/);
    }

    expect(screen.getByText('External')).toBeTruthy();
  });

  it('falls back to the default avatar and cover, and renders the card chrome', () => {
    const { container } = renderCard({ ...baseCard, developerAvatarUrl: '', coverImageUrl: '' });

    const avatar = container.querySelector('.app-card-avatar') as HTMLImageElement | null;
    const cover = container.querySelector('.app-card-cover') as HTMLImageElement | null;
    expect(avatar).not.toBeNull();
    expect(cover).not.toBeNull();
    expect(avatar!.getAttribute('src')).toBe(DEFAULT_AVATAR_SRC);
    expect(cover!.getAttribute('src')).toBe(DEFAULT_COVER_SRC);
    expect(avatar!.getAttribute('src')).not.toBe('');
    expect(cover!.getAttribute('src')).not.toBe('');

    expect(screen.getByText('Blog')).toBeTruthy();
    expect(container.querySelector('.app-card-title-band')).not.toBeNull();

    const tags = Array.from(container.querySelectorAll('.app-card-tag')).map(tag => tag.textContent);
    expect(tags).toEqual(['#java', '#spring', '#graal']);

    expect(screen.getByText('3 min setup')).toBeTruthy();
    expect(screen.getByText(`Added ${dayjs('2026-01-15').format('LL')}`)).toBeTruthy();
  });

  it('uses the avatar and cover from the entity when present', () => {
    const { container } = renderCard({ ...baseCard, developerAvatarUrl: '/custom/avatar.png', coverImageUrl: '/custom/cover.png' });

    expect(container.querySelector('.app-card-avatar')!.getAttribute('src')).toBe('/custom/avatar.png');
    expect(container.querySelector('.app-card-cover')!.getAttribute('src')).toBe('/custom/cover.png');
  });

  it('keeps the bookmark, menu and footer slots optional', () => {
    const { container, rerender } = renderCard(baseCard);

    expect(container.querySelector('.app-card-bookmark')).toBeNull();
    expect(container.querySelector('.app-card-menu')).toBeNull();
    expect(container.querySelector('.app-card-footer')).toBeNull();

    rerender(
      <AppCard
        card={baseCard}
        bookmark={<button type="button">bookmark-slot</button>}
        menu={<button type="button">menu-slot</button>}
        footer={<span>footer-slot</span>}
      />,
    );

    expect(container.querySelector('.app-card-bookmark')).not.toBeNull();
    expect(container.querySelector('.app-card-menu')).not.toBeNull();
    expect(container.querySelector('.app-card-footer')).not.toBeNull();
    expect(screen.getByText('footer-slot')).toBeTruthy();
  });

  it('renders the empty tag hint when the card has no tags', () => {
    const { container } = renderCard({ ...baseCard, tags: null });

    expect(container.querySelector('.app-card-tag')).toBeNull();
    expect(screen.getByText('No tags')).toBeTruthy();
  });

  it('adds an accent class only for known service keys', () => {
    const blog = renderCard({ ...baseCard, serviceKey: 'blog' });
    expect(blog.container.querySelector('.app-card')!.classList.contains('app-card--blog')).toBe(true);

    blog.unmount();

    const store = renderCard({ ...baseCard, serviceKey: 'store' });
    expect(store.container.querySelector('.app-card')!.classList.contains('app-card--store')).toBe(true);

    store.unmount();

    const unknown = renderCard({ ...baseCard, serviceKey: '../evil' });
    const cardClasses = Array.from(unknown.container.querySelector('.app-card')!.classList);
    expect(cardClasses.filter(name => name.startsWith('app-card--'))).toEqual([]);

    unknown.unmount();

    const missing = renderCard({ ...baseCard, serviceKey: null });
    const missingClasses = Array.from(missing.container.querySelector('.app-card')!.classList);
    expect(missingClasses.filter(name => name.startsWith('app-card--'))).toEqual([]);
  });

  it('wraps the avatar for the accent disc and keeps the cover framed', () => {
    const { container } = renderCard(baseCard);
    expect(container.querySelector('.app-card-avatar-wrap .app-card-avatar')).not.toBeNull();
    expect(container.querySelector('.app-card-cover-wrap .app-card-cover')).not.toBeNull();
  });
});
