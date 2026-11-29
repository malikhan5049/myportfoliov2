import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';

import type { IAppCard } from 'app/shared/model/app-card.model';

const { loadMenuLinksMock } = vi.hoisted(() => ({ loadMenuLinksMock: vi.fn() }));

vi.mock('./load-landing-menu-links', () => ({
  loadLandingMenuLinks: loadMenuLinksMock,
}));

import { CardMenu } from './card-menu';

const translations = {
  'landing.card.menuLinks': 'Menu',
  'landing.card.noMenuLinks': 'No menu links',
  'blogLanding.menu.posts': 'Posts',
  // A colliding key that a shared namespace would have overwritten: it must never be the label source.
  'landing.menu.posts': 'Collision',
};

const blogCard: IAppCard = {
  id: 1,
  title: 'Blog',
  internal: true,
  serviceKey: 'blog',
  targetUrl: '/blog',
};

const storeCard: IAppCard = {
  id: 2,
  title: 'Store',
  internal: true,
  serviceKey: 'store',
  targetUrl: '/store',
};

const externalCard: IAppCard = {
  id: 3,
  title: 'Portfolio repo',
  internal: false,
  targetUrl: 'https://github.com/x/y',
  menuLinks: '[{"label":"Repo","url":"https://github.com/x/y"}]',
};

const renderMenu = (card: IAppCard) =>
  render(
    <MemoryRouter>
      <CardMenu card={card} />
    </MemoryRouter>,
  );

const toggleMenu = (container: HTMLElement) => {
  const toggle = container.querySelector('[data-cy="appCard-menuToggle"]') as HTMLButtonElement | null;
  expect(toggle).not.toBeNull();
  fireEvent.click(toggle!);
  return toggle!;
};

describe('CardMenu', () => {
  beforeEach(() => {
    loadMenuLinksMock.mockReset();
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
  });

  it('renders only the federation links of an internal card, using the remote namespaced i18n key', async () => {
    loadMenuLinksMock.mockResolvedValue([{ id: 'blog-posts', labelKey: 'blogLanding.menu.posts', to: '/blog/posts', icon: 'book' }]);

    const { container } = renderMenu(blogCard);
    toggleMenu(container);

    const label = await screen.findByText('Posts');
    expect(label).toBeTruthy();
    expect(screen.queryByText('Collision')).toBeNull();

    expect(loadMenuLinksMock).toHaveBeenCalledWith('blog');

    const links = container.querySelectorAll('.card-menu-list a');
    expect(links).toHaveLength(1);
    expect(links[0].getAttribute('href')).toBe('/blog/posts');
    expect(links[0].getAttribute('target')).toBeNull();
    expect(links[0].getAttribute('data-label-key')).toBe('blogLanding.menu.posts');
  });

  it('keeps the kebab usable and empty for an internal card whose remote loader rejects', async () => {
    loadMenuLinksMock.mockRejectedValue(new Error('store is down'));

    const { container } = renderMenu(storeCard);
    toggleMenu(container);

    expect(await screen.findByText('No menu links')).toBeTruthy();
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(0);
    expect(container.querySelector('[data-cy="appCard-menuToggle"]')).not.toBeNull();
    expect(loadMenuLinksMock).toHaveBeenCalledWith('store');
  });

  it('renders admin-defined links of an external card as safe external anchors', async () => {
    const { container } = renderMenu(externalCard);
    toggleMenu(container);

    const link = (await screen.findByText('Repo')).closest('a') as HTMLAnchorElement;
    expect(link).not.toBeNull();
    expect(link.getAttribute('href')).toBe('https://github.com/x/y');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
    expect(loadMenuLinksMock).not.toHaveBeenCalled();
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(1);
  });

  it('parses invalid menuLinks json defensively', async () => {
    const { container } = renderMenu({ ...externalCard, id: 4, menuLinks: '{not json' });
    toggleMenu(container);

    expect(await screen.findByText('No menu links')).toBeTruthy();
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(0);
  });

  it('ignores menuLinks on internal cards and only contributes remote links', async () => {
    loadMenuLinksMock.mockResolvedValue([]);

    const { container } = renderMenu({ ...blogCard, menuLinks: externalCard.menuLinks });
    toggleMenu(container);

    expect(await screen.findByText('No menu links')).toBeTruthy();
    expect(screen.queryByText('Repo')).toBeNull();
  });
});
