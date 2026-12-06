import { registerTranslations } from 'app/shared/reducers/locale';

import entityMenuSource from '../entities/menu.tsx?raw';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string };

/**
 * Landing menu links of the payments service, rendered by the host service catalog.
 *
 * Derived from the generated entity menu so a `jhipster entity` run shows up in the card with no manual edit.
 * Labels are the generated `global.menu.entities.*` keys, registered through `registerTranslations()` because all
 * microfrontend translations are merged into the translator shared with the host application.
 * A link may only be exported together with a gateway-reachable route (the gateway mounts only this remote's
 * `entities/routes.tsx` under `payments/*`); `menu-links.spec.tsx` guards the drift.
 */
export const parseEntityMenuLinks = (source: string): LandingMenuLink[] =>
  [...source.matchAll(/<MenuItem\b[^>]*\bto="([^"]+)"[^>]*>\s*<Translate\s+contentKey="([^"]+)"/g)]
    .map(([, to, labelKey]) => ({ to, labelKey }))
    .filter(link => link.to.startsWith('/payments/'))
    .map(link => ({ id: link.to.split('/').filter(Boolean).pop() as string, labelKey: link.labelKey, to: link.to }));

export const landingMenuLinks: LandingMenuLink[] = parseEntityMenuLinks(entityMenuSource);

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
