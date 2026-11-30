import { beforeEach, describe, expect, it, vi } from 'vitest';

import { loadLandingMenuLinks } from './load-landing-menu-links';

const { loadRemote } = vi.hoisted(() => ({ loadRemote: vi.fn() }));

vi.mock('@module-federation/runtime', () => ({ loadRemote }));

const blogMenuLinks = [{ id: 'posts', labelKey: 'blogLanding.menu.posts', to: '/blog/post' }];
const storeMenuLinks = [{ id: 'products', labelKey: 'storeLanding.menu.products', to: '/store/product' }];

// The exposes default export an async function, mimic that shape.
const menuLinksModule = (links: { id: string; labelKey: string; to: string }[]) =>
  Promise.resolve({ default: () => Promise.resolve(links) });

describe('loadLandingMenuLinks', () => {
  beforeEach(() => {
    loadRemote.mockReset();
    loadRemote.mockImplementation((remote: string) => {
      switch (remote) {
        case 'blog/landing-menu-links':
          return menuLinksModule(blogMenuLinks);
        case 'store/landing-menu-links':
          return menuLinksModule(storeMenuLinks);
        default:
          return Promise.reject(new Error(`Module "${remote}" does not exist in container.`));
      }
    });
  });

  it('returns the menu links of the requested microfrontend', async () => {
    await expect(loadLandingMenuLinks('blog')).resolves.toEqual(blogMenuLinks);
    expect(loadRemote).toHaveBeenCalledWith('blog/landing-menu-links');
    expect(loadRemote).not.toHaveBeenCalledWith('store/landing-menu-links');
  });

  it('returns an empty list when the remote exposes no landing menu links', async () => {
    await expect(loadLandingMenuLinks('missing')).resolves.toEqual([]);
  });
});
