import { registerTranslations } from 'app/shared/reducers/locale';

import entityMenuSource from '../entities/menu.tsx?raw';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string; authorities?: string[] };

const ENTITY_MENU_ITEM_PATTERN = /<MenuItem\b[^>]*\bto="([^"]+)"[^>]*>\s*<Translate\s+contentKey="([^"]+)"/g;

/**
 * Maps a generated entity translation key (`global.menu.entities.mfgCardProduct`) to the landing menu key
 * (`mfgLanding.menu.cardProduct`), whose translations live in the mfg landing i18n files.
 */
const toLandingLabelKey = (contentKey: string): string => {
  const entityName = contentKey.slice(contentKey.lastIndexOf('.') + 1).replace(/^mfg/, '');
  return `mfgLanding.menu.${entityName.charAt(0).toLowerCase()}${entityName.slice(1)}`;
};

/**
 * Derives the landing links from the generated entity menu source.
 * Only mfg routes are kept; the link id is the last route segment.
 */
export const parseEntityMenuLinks = (source: string): LandingMenuLink[] =>
  [...source.matchAll(ENTITY_MENU_ITEM_PATTERN)]
    .map(([, to, contentKey]) => ({ id: to.split('/').pop() ?? '', labelKey: toLandingLabelKey(contentKey), to }))
    .filter(link => link.to.startsWith('/mfg/'));

/**
 * Landing menu links of the mfg service, rendered by the host service catalog.
 * Labels are namespaced (`mfgLanding.*`) because all microfrontend translations are merged into the translator
 * shared with the host application.
 * The browse, calendar, plan and favourites links are available to every user; the generated entity screens are admin-only.
 * Entity links are derived from the generated entity menu (`app/entities/menu.tsx`) — `menu-links.spec.tsx` guards the drift.
 */
export const landingMenuLinks: LandingMenuLink[] = [
  { id: 'browse', labelKey: 'mfgLanding.menu.browse', to: '/mfg/browse' },
  { id: 'calendar', labelKey: 'mfgLanding.menu.calendar', to: '/mfg/calendar' },
  { id: 'plan', labelKey: 'mfgLanding.menu.plan', to: '/mfg/plan' },
  { id: 'favourites', labelKey: 'mfgLanding.menu.favourites', to: '/mfg/favourites' },
  ...parseEntityMenuLinks(entityMenuSource).map(link => ({ ...link, authorities: ['ROLE_ADMIN'] })),
];

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
