import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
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
  'blogLanding.menu.tags': 'Tags',
  'mfgLanding.menu.browse': 'Browse',
  'mfgLanding.menu.offer': 'Offer',
  // A colliding key that a shared namespace would have overwritten: it must never be the label source.
  'landing.menu.posts': 'Collision',
};

const gatedLinks = [
  { id: 'browse', labelKey: 'mfgLanding.menu.browse', to: '/mfg/browse' },
  { id: 'offer', labelKey: 'mfgLanding.menu.offer', to: '/mfg/offer', authorities: ['ROLE_ADMIN'] },
];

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

const renderMenu = (card: IAppCard, authorities?: string[]) =>
  render(
    <MemoryRouter>
      <CardMenu card={card} authorities={authorities} />
    </MemoryRouter>,
  );

const getToggle = (container: HTMLElement) => {
  const toggle = container.querySelector('[data-cy="appCard-menuToggle"]') as HTMLButtonElement | null;
  expect(toggle).not.toBeNull();
  return toggle!;
};

const toggleMenu = (container: HTMLElement) => {
  const toggle = getToggle(container);
  fireEvent.click(toggle);
  return toggle;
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
    // Belt and braces for R2: the rejection path of the loader must never break the card, even though
    // `loadLandingMenuLinks` already folds a failed remote into `[]`.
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

  it('renders the empty state without menu semantics so the status message is not a menu child', async () => {
    loadMenuLinksMock.mockResolvedValue([]);

    const { container } = renderMenu(blogCard);
    toggleMenu(container);

    const empty = await screen.findByText('No menu links');
    expect(empty.getAttribute('role')).toBe('status');

    const list = container.querySelector('[data-cy="appCard-menuList"]') as HTMLElement;
    expect(list).not.toBeNull();
    expect(list.getAttribute('role')).toBeNull();
    // `aria-required-children` forbids a `status` paragraph as the only child of a menu.
    expect(screen.queryByRole('menu')).toBeNull();
  });

  it('ignores menuLinks on internal cards and only contributes remote links', async () => {
    loadMenuLinksMock.mockResolvedValue([]);

    const { container } = renderMenu({ ...blogCard, menuLinks: externalCard.menuLinks });
    toggleMenu(container);

    expect(await screen.findByText('No menu links')).toBeTruthy();
    expect(screen.queryByText('Repo')).toBeNull();
  });

  it('is a closed disclosure by default and exposes menu semantics only while open', async () => {
    loadMenuLinksMock.mockResolvedValue([{ id: 'blog-posts', labelKey: 'blogLanding.menu.posts', to: '/blog/posts' }]);

    const { container } = renderMenu(blogCard);
    const toggle = getToggle(container);

    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(toggle.getAttribute('aria-haspopup')).toBe('menu');
    expect(screen.queryByRole('menu')).toBeNull();

    fireEvent.click(toggle);

    const menu = await screen.findByRole('menu');
    expect(menu.getAttribute('data-cy')).toBe('appCard-menuList');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    await screen.findByRole('menuitem');
    expect(screen.getAllByRole('menuitem')).toHaveLength(1);
  });

  it('closes on Escape and on a click outside the menu', async () => {
    loadMenuLinksMock.mockResolvedValue([{ id: 'blog-posts', labelKey: 'blogLanding.menu.posts', to: '/blog/posts' }]);

    const { container } = renderMenu(blogCard);
    toggleMenu(container);

    const menu = await screen.findByRole('menu');
    expect(menu.classList.contains('show')).toBe(true);

    fireEvent.keyDown(menu, { key: 'Escape' });

    // react-bootstrap keeps the menu node mounted after its first open and only drops the `show` class.
    await waitFor(() => expect(container.querySelector('.card-menu-list.show')).toBeNull());
    expect(getToggle(container).getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(getToggle(container));

    toggleMenu(container);
    await waitFor(() => expect(container.querySelector('.card-menu-list.show')).not.toBeNull());

    fireEvent.click(document.body);

    await waitFor(() => expect(container.querySelector('.card-menu-list.show')).toBeNull());
  });

  it('moves focus between menu items with the arrow keys', async () => {
    loadMenuLinksMock.mockResolvedValue([
      { id: 'blog-posts', labelKey: 'blogLanding.menu.posts', to: '/blog/posts' },
      { id: 'blog-tags', labelKey: 'blogLanding.menu.tags', to: '/blog/tags' },
    ]);

    const { container } = renderMenu(blogCard);
    toggleMenu(container);

    const menu = await screen.findByRole('menu');
    await waitFor(() => expect(menu.querySelectorAll('a')).toHaveLength(2));
    const [first, second] = Array.from(menu.querySelectorAll('a'));

    fireEvent.keyDown(menu, { key: 'ArrowDown' });
    expect(document.activeElement).toBe(first);

    fireEvent.keyDown(first, { key: 'ArrowDown' });
    expect(document.activeElement).toBe(second);

    fireEvent.keyDown(second, { key: 'ArrowUp' });
    expect(document.activeElement).toBe(first);
  });

  it('drops the previous service links when the card serviceKey changes', async () => {
    loadMenuLinksMock.mockResolvedValueOnce([{ id: 'blog-posts', labelKey: 'blogLanding.menu.posts', to: '/blog/posts' }]);
    loadMenuLinksMock.mockResolvedValueOnce([]);

    const { container, rerender } = renderMenu(blogCard);
    toggleMenu(container);
    expect(await screen.findByText('Posts')).toBeTruthy();

    rerender(
      <MemoryRouter>
        <CardMenu card={storeCard} />
      </MemoryRouter>,
    );

    expect(await screen.findByText('No menu links')).toBeTruthy();
    await waitFor(() => expect(screen.queryByText('Posts')).toBeNull());
    expect(loadMenuLinksMock).toHaveBeenLastCalledWith('store');
  });

  it('renders duplicate admin urls without dropping entries', async () => {
    const duplicated = JSON.stringify([
      { label: 'Repo', url: 'https://github.com/x/y' },
      { label: 'Repo mirror', url: 'https://github.com/x/y' },
    ]);

    const { container } = renderMenu({ ...externalCard, id: 5, menuLinks: duplicated });
    toggleMenu(container);

    expect(await screen.findByText('Repo mirror')).toBeTruthy();
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(2);
  });

  it('hides admin-gated internal links from a non-admin user', async () => {
    loadMenuLinksMock.mockResolvedValue(gatedLinks);

    const { container } = renderMenu(blogCard, ['ROLE_USER']);
    toggleMenu(container);

    expect(await screen.findByText('Browse')).toBeTruthy();
    expect(screen.queryByText('Offer')).toBeNull();
    await waitFor(() => expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(1));
    expect(screen.getAllByRole('menuitem')).toHaveLength(1);
  });

  it('shows admin-gated internal links to an admin user', async () => {
    loadMenuLinksMock.mockResolvedValue(gatedLinks);

    const { container } = renderMenu(blogCard, ['ROLE_USER', 'ROLE_ADMIN']);
    toggleMenu(container);

    expect(await screen.findByText('Browse')).toBeTruthy();
    expect(await screen.findByText('Offer')).toBeTruthy();
    await waitFor(() => expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(2));
  });

  it('shows only ungated links when no authorities are provided', async () => {
    loadMenuLinksMock.mockResolvedValue(gatedLinks);

    const { container } = renderMenu(blogCard);
    toggleMenu(container);

    expect(await screen.findByText('Browse')).toBeTruthy();
    expect(screen.queryByText('Offer')).toBeNull();
    await waitFor(() => expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(1));
  });

  it('shows only ungated links when authorities are empty', async () => {
    loadMenuLinksMock.mockResolvedValue(gatedLinks);

    const { container } = renderMenu(blogCard, []);
    toggleMenu(container);

    expect(await screen.findByText('Browse')).toBeTruthy();
    expect(screen.queryByText('Offer')).toBeNull();
    await waitFor(() => expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(1));
  });

  it('renders the empty state when every internal link is filtered out by authorities', async () => {
    loadMenuLinksMock.mockResolvedValue([gatedLinks[1]]);

    const { container } = renderMenu(blogCard, ['ROLE_USER']);
    toggleMenu(container);

    const empty = await screen.findByText('No menu links');
    expect(empty.getAttribute('role')).toBe('status');
    expect(screen.queryByRole('menu')).toBeNull();
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(0);
  });

  it('leaves external menuLinks unaffected by authorities', async () => {
    const { container } = renderMenu(externalCard, ['ROLE_USER']);
    toggleMenu(container);

    const link = (await screen.findByText('Repo')).closest('a') as HTMLAnchorElement;
    expect(link).not.toBeNull();
    expect(link.getAttribute('href')).toBe('https://github.com/x/y');
    expect(container.querySelectorAll('.card-menu-list a')).toHaveLength(1);
    expect(loadMenuLinksMock).not.toHaveBeenCalled();
  });

  it('caps the popover against the viewport and scrolls when the catalog is long', async () => {
    // A service may expose an unbounded number of landing links (mfg already ships seven). Without a cap
    // the popover grows one row per link, paints past the bottom of the viewport and the tail of the list
    // becomes unreachable: capping the height and scrolling moves that overflow *inside* the menu.
    const longCatalog = JSON.stringify(
      Array.from({ length: 7 }, (_, index) => ({ label: `Link ${index + 1}`, url: `https://example.com/${index + 1}` })),
    );

    const { container } = renderMenu({ ...externalCard, id: 6, menuLinks: longCatalog });
    toggleMenu(container);

    const list = container.querySelector('[data-cy="appCard-menuList"]') as HTMLElement;
    await waitFor(() => expect(list.querySelectorAll('a')).toHaveLength(7));

    expect(list.style.maxHeight).toContain('vh');
    expect(list.style.overflowY).toBe('auto');
  });
});
