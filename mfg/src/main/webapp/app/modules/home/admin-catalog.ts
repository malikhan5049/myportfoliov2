import { landingMenuLinks, type LandingMenuLink } from 'app/landing/menu-links';

export interface AdminEntityGroup {
  id: string;
  titleKey: string;
  links: LandingMenuLink[];
}

/**
 * Presentation grouping of the generated admin entities. Entity routes and labels come from `landingMenuLinks`,
 * this metadata only decides which group a shortcut belongs to and in which order the groups render.
 */
export const ADMIN_GROUP_DEFINITIONS: { id: string; titleKey: string; entityIds: string[] }[] = [
  {
    id: 'catalogue',
    titleKey: 'home.admin.groups.catalogue',
    entityIds: ['card-product', 'merchant', 'branch', 'sale-season', 'membership-programme'],
  },
  {
    id: 'offers',
    titleKey: 'home.admin.groups.offers',
    entityIds: ['offer', 'offer-window', 'eligibility-rule'],
  },
  {
    id: 'finance',
    titleKey: 'home.admin.groups.finance',
    entityIds: ['user-card', 'budget-envelope', 'commitment', 'commitment-item', 'savings-event'],
  },
  {
    id: 'signals',
    titleKey: 'home.admin.groups.signals',
    entityIds: ['preference-signal', 'usage-event'],
  },
];

const ENTITY_DESCRIPTION_KEYS: Record<string, string> = {
  'card-product': 'home.admin.entities.cardProduct',
  merchant: 'home.admin.entities.merchant',
  branch: 'home.admin.entities.branch',
  'sale-season': 'home.admin.entities.saleSeason',
  'membership-programme': 'home.admin.entities.membershipProgramme',
  offer: 'home.admin.entities.offer',
  'offer-window': 'home.admin.entities.offerWindow',
  'eligibility-rule': 'home.admin.entities.eligibilityRule',
  'user-card': 'home.admin.entities.userCard',
  'budget-envelope': 'home.admin.entities.budgetEnvelope',
  commitment: 'home.admin.entities.commitment',
  'commitment-item': 'home.admin.entities.commitmentItem',
  'savings-event': 'home.admin.entities.savingsEvent',
  'preference-signal': 'home.admin.entities.preferenceSignal',
  'usage-event': 'home.admin.entities.usageEvent',
};

const toCamelCase = (id: string): string =>
  id
    .split('-')
    .map((segment, index) => (index === 0 ? segment : `${segment.charAt(0).toUpperCase()}${segment.slice(1)}`))
    .join('');

export const entityDescriptionKey = (id: string): string => ENTITY_DESCRIPTION_KEYS[id] ?? `home.admin.entities.${toCamelCase(id)}`;

/**
 * Maps the landing menu links (minus the public browse link) into the admin groups, in definition order.
 * Unknown entity ids are ignored, so generated entities without presentation metadata never break the landing.
 */
export const buildAdminGroups = (links: LandingMenuLink[] = landingMenuLinks): AdminEntityGroup[] => {
  const linksById = new Map(links.filter(link => link.id !== 'browse').map(link => [link.id, link]));
  return ADMIN_GROUP_DEFINITIONS.map(definition => ({
    id: definition.id,
    titleKey: definition.titleKey,
    links: definition.entityIds.map(id => linksById.get(id)).filter((link): link is LandingMenuLink => Boolean(link)),
  })).filter(group => group.links.length > 0);
};
