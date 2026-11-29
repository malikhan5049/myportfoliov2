export type LandingDensity = 'comfortable' | 'compact';

export type LandingSettings = {
  defaultClassification: string;
  density: LandingDensity;
  hiddenClassifications: string[];
  showEngagement: boolean;
};

export const DEFAULT_LANDING_SETTINGS: LandingSettings = {
  defaultClassification: 'all',
  density: 'comfortable',
  hiddenClassifications: [],
  showEngagement: true,
};
