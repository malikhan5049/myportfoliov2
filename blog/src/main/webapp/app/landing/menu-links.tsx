import { registerTranslations } from 'app/shared/reducers/locale';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string };

/**
 * Landing menu links of the blog service, rendered by the host service catalog.
 * Labels are namespaced (`blogLanding.*`) because all microfrontend translations are merged into the translator
 * shared with the host application.
 * Keep this list in sync with the generated entity menu (`app/entities/menu.tsx`) — `menu-links.spec.tsx` guards the drift.
 */
export const landingMenuLinks: LandingMenuLink[] = [
  { id: 'blog', labelKey: 'blogLanding.menu.blogs', to: '/blog/blog' },
  { id: 'post', labelKey: 'blogLanding.menu.posts', to: '/blog/post' },
  { id: 'tag', labelKey: 'blogLanding.menu.tags', to: '/blog/tag' },
];

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
