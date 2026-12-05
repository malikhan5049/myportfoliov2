import { registerTranslations } from 'app/shared/reducers/locale';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
export type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string };

/**
 * Landing menu links of the payments service, rendered by the host service catalog.
 *
 * Deliberately empty: the gateway mounts only this remote's `entities/routes.tsx` under `payments/*`, and that module
 * wires up no route besides its `*` not-found page. Any link exported here would therefore 404 through the gateway.
 * The service-catalog card opens the standalone webapp instead (`target_url`, dev port 9004), where the service shell
 * and `/admin` exist; the quick links of `home.tsx` are unaffected because the home page is only rendered standalone.
 *
 * A link may only be added together with a gateway-reachable route (a generated entity registers one); the drift guard
 * in `menu-links.spec.tsx` fails until both sides match. Labels are namespaced (`paymentsLanding.*`) because all
 * microfrontend translations are merged into the translator shared with the host application.
 */
export const landingMenuLinks: LandingMenuLink[] = [];

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
