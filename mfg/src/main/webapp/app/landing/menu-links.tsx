import { registerTranslations } from 'app/shared/reducers/locale';

// Register the microfrontend translations as soon as the host loads this module, so the menu labels resolve.
await registerTranslations();

/** Mirrors `LandingMenuLink` of the host, microfrontends cannot import from the gateway application. */
type LandingMenuLink = { id: string; labelKey: string; to: string; icon?: string };

/**
 * Landing menu links of the mfg service, rendered by the host service catalog.
 * Labels are namespaced (`mfgLanding.*`) because all microfrontend translations are merged into the translator
 * shared with the host application.
 * Keep this list in sync with the generated entity menu (`app/entities/menu.tsx`) — `menu-links.spec.tsx` guards the drift.
 */
export const landingMenuLinks: LandingMenuLink[] = [
  { id: 'card-product', labelKey: 'mfgLanding.menu.cardProduct', to: '/mfg/card-product' },
  { id: 'user-card', labelKey: 'mfgLanding.menu.userCard', to: '/mfg/user-card' },
  { id: 'merchant', labelKey: 'mfgLanding.menu.merchant', to: '/mfg/merchant' },
  { id: 'branch', labelKey: 'mfgLanding.menu.branch', to: '/mfg/branch' },
  { id: 'offer', labelKey: 'mfgLanding.menu.offer', to: '/mfg/offer' },
  { id: 'offer-window', labelKey: 'mfgLanding.menu.offerWindow', to: '/mfg/offer-window' },
  { id: 'eligibility-rule', labelKey: 'mfgLanding.menu.eligibilityRule', to: '/mfg/eligibility-rule' },
  { id: 'membership-programme', labelKey: 'mfgLanding.menu.membershipProgramme', to: '/mfg/membership-programme' },
  { id: 'commitment', labelKey: 'mfgLanding.menu.commitment', to: '/mfg/commitment' },
  { id: 'commitment-item', labelKey: 'mfgLanding.menu.commitmentItem', to: '/mfg/commitment-item' },
  { id: 'savings-event', labelKey: 'mfgLanding.menu.savingsEvent', to: '/mfg/savings-event' },
  { id: 'budget-envelope', labelKey: 'mfgLanding.menu.budgetEnvelope', to: '/mfg/budget-envelope' },
  { id: 'sale-season', labelKey: 'mfgLanding.menu.saleSeason', to: '/mfg/sale-season' },
  { id: 'preference-signal', labelKey: 'mfgLanding.menu.preferenceSignal', to: '/mfg/preference-signal' },
  { id: 'usage-event', labelKey: 'mfgLanding.menu.usageEvent', to: '/mfg/usage-event' },
];

export default (): Promise<LandingMenuLink[]> => Promise.resolve(landingMenuLinks);
