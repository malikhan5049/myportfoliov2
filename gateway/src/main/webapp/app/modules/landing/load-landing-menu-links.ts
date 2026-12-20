import { loadRemote } from '@module-federation/runtime';

/**
 * A link the host renders in a service card menu, contributed by a microfrontend.
 * `labelKey` is a fully qualified i18n key (e.g. `blogLanding.menu.posts`): every microfrontend uses its own
 * namespace, as all translations are merged into the translator shared with the host application.
 */
export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string; authorities?: string[] };

/** Shape of the `./landing-menu-links` expose of a microfrontend. */
type LandingMenuLinksModule = {
  default: LandingMenuLink[] | (() => LandingMenuLink[] | Promise<LandingMenuLink[]>);
};

/**
 * Loads the landing menu links exposed by a microfrontend.
 * A microfrontend that cannot be loaded, or that does not expose valid links, contributes no entries:
 * the service catalog must stay usable when one of its services is down.
 */
export const loadLandingMenuLinks = async (serviceKey: string): Promise<LandingMenuLink[]> => {
  try {
    const remote = await loadRemote<LandingMenuLinksModule>(`${serviceKey}/landing-menu-links`);
    const exposed = remote?.default;
    const links = typeof exposed === 'function' ? await exposed() : exposed;
    return Array.isArray(links) ? links : [];
  } catch {
    return [];
  }
};
