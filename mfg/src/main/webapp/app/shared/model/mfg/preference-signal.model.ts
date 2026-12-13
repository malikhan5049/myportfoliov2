import dayjs from 'dayjs';

import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';
import { IMerchant } from 'app/shared/model/mfg/merchant.model';

export interface IPreferenceSignal {
  id?: number;
  userKey?: string;
  category?: keyof typeof OfferCategory | null;
  attribute?: string | null;
  weight?: number | null;
  updatedAt?: dayjs.Dayjs | null;
  merchant?: IMerchant | null;
}

export const defaultValue: Readonly<IPreferenceSignal> = {};
