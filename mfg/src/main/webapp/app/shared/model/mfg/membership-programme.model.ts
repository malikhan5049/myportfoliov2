export interface IMembershipProgramme {
  id?: number;
  name?: string;
  price?: number | null;
  renewalPeriod?: string | null;
  affiliateUrl?: string | null;
}

export const defaultValue: Readonly<IMembershipProgramme> = {};
