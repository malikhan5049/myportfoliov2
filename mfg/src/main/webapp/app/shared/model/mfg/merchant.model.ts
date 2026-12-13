import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';

export interface IMerchant {
  id?: number;
  nameEn?: string;
  nameAr?: string | null;
  slug?: string;
  category?: keyof typeof OfferCategory;
  logo?: string | null;
  website?: string | null;
  phone?: string | null;
  appUrl?: string | null;
}

export const defaultValue: Readonly<IMerchant> = {};
