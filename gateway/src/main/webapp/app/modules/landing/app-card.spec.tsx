import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';
import dayjs from 'dayjs';

import 'app/config/dayjs';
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
  'landing.card.editCover': 'Change cover image',
  'landing.card.coverTooLarge': 'Choose an image of 1 MB or smaller',
  'landing.card.coverWrongType': 'Choose a PNG, JPEG, GIF or WebP image',
  'landing.card.status.down': 'Down',
  'landing.card.status.notRunning': 'Not running',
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

const pngFile = () => new File([new Uint8Array(8)], 'cover.png', { type: 'image/png' });

const linkAttributes = (container: HTMLElement) => {
  const titleLink = container.querySelector('.app-card-title-link') as HTMLAnchorElement | null;
  const openLink = container.querySelector('.app-card-open') as HTMLAnchorElement | null;
  expect(titleLink).not.toBeNull();
  expect(openLink).not.toBeNull();
  return { titleLink: titleLink!, openLink: openLink! };
};

// jsdom never applies SCSS, so the source is read directly. The candidate list keeps the spec
// working whether Vitest is launched from the app (workspace scripts) or from the repo root.
const candidates = [
  'app/modules/landing/app-card.scss',
  'src/main/webapp/app/modules/landing/app-card.scss',
  'gateway/src/main/webapp/app/modules/landing/app-card.scss',
];
const cardStyles = (() => {
  const filePath = candidates.map(candidate => path.resolve(process.cwd(), candidate)).find(existsSync);
  if (!filePath) {
    throw new Error(`app-card.scss not found from ${process.cwd()}`);
  }
  return readFileSync(filePath, 'utf8');
})();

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

    // The overflow chip also carries `.app-card-tag`; exclude it so the real tags stay asserted.
    const tags = Array.from(container.querySelectorAll('.app-card-tag:not(.app-card-tag--more)')).map(tag => tag.textContent);
    expect(tags).toEqual(['#java', '#spring', '#graal']);

    expect(screen.getByText('3 min setup')).toBeTruthy();
    // Literal date proves the localizedFormat plugin is registered (without it `LL` renders as "LL").
    expect(screen.getByText('Added January 15, 2026')).toBeTruthy();
  });

  it('renders a +N overflow chip only when there are more than two tags', () => {
    const two = render(<AppCard card={{ ...baseCard, tags: 'alpha, beta' }} />);
    expect(two.container.querySelector('[data-cy="appCardTagOverflow"]')).toBeNull();

    const four = render(<AppCard card={{ ...baseCard, tags: 'alpha, beta, gamma, delta' }} />);
    expect(four.container.querySelector('[data-cy="appCardTagOverflow"]')?.textContent).toBe('+2');
  });

  it('renders the overflow chip as the last tag sibling so the compact cap never hides it', () => {
    const { container } = render(<AppCard card={{ ...baseCard, tags: 'alpha, beta, gamma' }} />);
    const chip = container.querySelector('[data-cy="appCardTagOverflow"]');

    expect(chip?.textContent).toBe('+1');
    expect(chip?.parentElement?.lastElementChild).toBe(chip);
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

  it('renders the cover edit button inside the cover wrap only when both props are provided', () => {
    const { container, rerender } = render(<AppCard card={baseCard} canEdit onCoverChange={() => undefined} />);
    const wrap = container.querySelector('.app-card-cover-wrap')!;
    const button = container.querySelector('.app-card-cover-edit') as HTMLButtonElement | null;
    expect(button).not.toBeNull();
    expect(button!.parentElement).toBe(wrap);
    expect(button!.getAttribute('aria-label')).toBe('Change cover image');

    rerender(<AppCard card={baseCard} onCoverChange={() => undefined} />);
    expect(container.querySelector('.app-card-cover-edit')).toBeNull();

    rerender(<AppCard card={baseCard} canEdit />);
    expect(container.querySelector('.app-card-cover-edit')).toBeNull();
  });

  it('calls onCoverChange with the card and file for a valid selection', () => {
    const onCoverChange = vi.fn();
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
    const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;
    expect(input.getAttribute('accept')).toBe('image/png,image/jpeg,image/gif,image/webp');

    const selected = pngFile();
    fireEvent.change(input, { target: { files: [selected] } });
    expect(onCoverChange).toHaveBeenCalledWith(baseCard, selected);
    expect(container.querySelector('.app-card-cover-error')).toBeNull();
  });

  it('shows the i18n error and does not call onCoverChange for an SVG', () => {
    const onCoverChange = vi.fn();
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
    fireEvent.change(container.querySelector('[data-cy="appCardCoverInput"]')!, {
      target: { files: [new File([new Uint8Array(8)], 'cover.svg', { type: 'image/svg+xml' })] },
    });
    expect(onCoverChange).not.toHaveBeenCalled();
    expect(screen.getByRole('alert').textContent).toBe('Choose a PNG, JPEG, GIF or WebP image');
  });

  it('clears the file input after a selection so the same file can be picked again', () => {
    const onCoverChange = vi.fn();
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
    const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;
    const selected = pngFile();

    // A jsdom file input stays empty unless a real selection happened, so seed a value first.
    Object.defineProperty(input, 'value', { configurable: true, writable: true, value: 'C:\\fakepath\\cover.png' });
    expect(input.value).toBe('C:\\fakepath\\cover.png');

    fireEvent.change(input, { target: { files: [selected] } });

    expect(onCoverChange).toHaveBeenCalledTimes(1);
    expect(onCoverChange).toHaveBeenCalledWith(baseCard, selected);
    expect(input.value).toBe('');
  });

  it('clears the validation error when a valid file is picked after a rejected one', () => {
    const onCoverChange = vi.fn();
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
    const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;

    fireEvent.change(input, { target: { files: [new File([new Uint8Array(8)], 'cover.svg', { type: 'image/svg+xml' })] } });
    expect(onCoverChange).not.toHaveBeenCalled();
    expect(screen.getByRole('alert').textContent).toBe('Choose a PNG, JPEG, GIF or WebP image');

    const selected = pngFile();
    fireEvent.change(input, { target: { files: [selected] } });

    expect(onCoverChange).toHaveBeenCalledTimes(1);
    expect(onCoverChange).toHaveBeenCalledWith(baseCard, selected);
    expect(container.querySelector('.app-card-cover-error')).toBeNull();
  });

  it('falls back to the default cover for an empty coverImageUrl', () => {
    const { container } = render(<AppCard card={{ ...baseCard, coverImageUrl: '' }} />);
    expect((container.querySelector('.app-card-cover') as HTMLImageElement).getAttribute('src')).toBe(DEFAULT_COVER_SRC);
  });

  it('keeps the card unchanged for UP', () => {
    const { container } = render(<AppCard card={baseCard} serviceStatus="UP" />);
    const article = container.querySelector('article')!;

    expect(article.classList.contains('app-card--down')).toBe(false);
    expect(article.classList.contains('app-card--not-running')).toBe(false);
    expect(container.querySelector('[data-cy="appCard-status"]')).toBeNull();
  });

  it('adds the down modifier and pill while keeping links enabled', () => {
    const { container } = render(<AppCard card={baseCard} serviceStatus="DOWN" />);
    const pill = container.querySelector('[data-cy="appCard-status"]')!;

    expect(container.querySelector('article')!.classList.contains('app-card--down')).toBe(true);
    expect(pill.classList.contains('app-card-status--down')).toBe(true);
    expect(pill.textContent).toContain('Down');
    container.querySelectorAll('a').forEach(link => expect(link.hasAttribute('href')).toBe(true));
  });

  it('disables the card links and shows the not-running pill', () => {
    const { container } = render(<AppCard card={baseCard} serviceStatus="NOT_RUNNING" />);
    const pill = container.querySelector('[data-cy="appCard-status"]')!;

    expect(container.querySelector('article')!.classList.contains('app-card--not-running')).toBe(true);
    expect(pill.classList.contains('app-card-status--not-running')).toBe(true);
    expect(pill.textContent).toContain('Not running');
    container.querySelectorAll('a').forEach(link => {
      expect(link.hasAttribute('href')).toBe(false);
      expect(link.getAttribute('aria-disabled')).toBe('true');
    });
  });

  it('renders the not-running pill in the header, directly after the source badge', () => {
    const { container } = render(<AppCard card={baseCard} serviceStatus="NOT_RUNNING" />);
    const header = container.querySelector('.app-card-header')!;
    const pill = header.querySelector('[data-cy="appCard-status"]')!;
    const badge = header.querySelector('[data-cy="appCard-sourceBadge"]')!;

    expect(pill).not.toBeNull();
    expect(badge.nextElementSibling).toBe(pill);
    expect(container.querySelector('.app-card-title-band')!.contains(pill)).toBe(false);
  });

  it('renders a disabled, non-interactive open pill and no cover editing for a not-running card', () => {
    const onCoverChange = vi.fn();
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} serviceStatus="NOT_RUNNING" />);

    const openLink = container.querySelector('.app-card-open') as HTMLAnchorElement;
    expect(openLink).not.toBeNull();
    expect(openLink.hasAttribute('href')).toBe(false);
    expect(openLink.getAttribute('aria-disabled')).toBe('true');

    const titleLink = container.querySelector('.app-card-title-link') as HTMLAnchorElement;
    expect(titleLink.hasAttribute('href')).toBe(false);
    expect(titleLink.getAttribute('aria-disabled')).toBe('true');

    expect(container.querySelector('[data-cy="appCardCoverEdit"]')).toBeNull();
    expect(container.querySelector('[data-cy="appCardCoverInput"]')).toBeNull();
    expect(container.querySelector('.app-card-cover-edit')).toBeNull();
    expect(container.querySelector('.app-card-cover-error')).toBeNull();
  });

  it('keeps the cover edit affordance for a running admin-editable card', () => {
    const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={() => undefined} serviceStatus="UP" />);

    expect(container.querySelector('[data-cy="appCardCoverEdit"]')).not.toBeNull();
    expect(container.querySelector('[data-cy="appCardCoverInput"]')).not.toBeNull();
    expect(container.querySelector('.app-card-open')!.hasAttribute('href')).toBe(true);
  });

  it('renders no status when serviceStatus is undefined', () => {
    const { container } = render(<AppCard card={baseCard} />);
    const article = container.querySelector('article')!;

    expect(article.classList.contains('app-card--down')).toBe(false);
    expect(article.classList.contains('app-card--not-running')).toBe(false);
    expect(container.querySelector('[data-cy="appCard-status"]')).toBeNull();
  });

  it('renders a card-level hitbox that mirrors the title link', () => {
    const { container } = render(<AppCard card={baseCard} />);
    const hitbox = container.querySelector('[data-cy="appCardHitbox"]') as HTMLAnchorElement;
    const titleLink = container.querySelector('.app-card-title-link') as HTMLAnchorElement;

    expect(hitbox).not.toBeNull();
    expect(hitbox.getAttribute('href')).toBe(titleLink.getAttribute('href'));
    expect(hitbox.getAttribute('tabindex')).toBe('-1');
    expect(hitbox.getAttribute('aria-hidden')).toBe('true');
  });

  it('makes the hitbox inert on a not-running card', () => {
    const { container } = render(<AppCard card={baseCard} serviceStatus="NOT_RUNNING" />);
    const hitbox = container.querySelector('[data-cy="appCardHitbox"]') as HTMLAnchorElement;

    expect(hitbox.hasAttribute('href')).toBe(false);
    expect(hitbox.getAttribute('aria-disabled')).toBe('true');
  });

  it('keeps the card controls above the hitbox, with the actions tier above the title and footer', () => {
    const { container } = render(<AppCard card={baseCard} footer={<button type="button">Upvote</button>} />);

    expect(container.querySelector('.app-card-footer')).not.toBeNull();
    expect(cardStyles).toMatch(/\.app-card-footer[^{]*\{[^}]*z-index:\s*2/);
    // The kebab dropdown is trapped inside the `.app-card-actions` stacking context, so that whole
    // context has to outrank the title band and the footer the open menu overlaps.
    expect(cardStyles).toMatch(/\.app-card-actions[^{]*\{[^}]*z-index:\s*3/);
  });

  it('grayscales the not-running header chrome without trapping the kebab under the hitbox', () => {
    // A non-`none` filter on `.app-card-header` would create a stacking context, and the whole header
    // (kebab and bookmark included) would paint beneath the hitbox at `z-index: 1`. The pill now lives
    // in the header, so the filter moves onto the individual chrome elements and the pill keeps its hue.
    const grayscaleRule = cardStyles.match(/\.app-card--not-running[^{]*\{[^}]*filter:\s*grayscale\(1\)/)?.[0] ?? '';

    expect(grayscaleRule).not.toBe('');
    expect(grayscaleRule).not.toContain('.app-card-header');
    expect(grayscaleRule).not.toContain('.app-card-status');
    expect(grayscaleRule).toContain('.app-card-actions');
    expect(cardStyles).toMatch(/\.app-card-actions[^{]*\{[^}]*z-index:\s*3/);
  });
});
