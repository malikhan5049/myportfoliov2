export type LandingDensity = 'comfortable' | 'compact';

export type LandingSettings = {
  defaultClassification: string;
  density: LandingDensity;
  hiddenClassifications: string[];
  showEngagement: boolean;
};

/**
 * Sentinel used by {@link LandingSettings.defaultClassification} to mean
 * "no default classification filter". It is never a real classification value,
 * so filtering must treat it as "show everything".
 */
export const ALL_CLASSIFICATIONS = 'all';

/** Number of cards requested per page by the landing feed. */
export const LANDING_PAGE_SIZE = 12;

export const DEFAULT_LANDING_SETTINGS: LandingSettings = {
  defaultClassification: ALL_CLASSIFICATIONS,
  density: 'comfortable',
  hiddenClassifications: [],
  showEngagement: true,
};
