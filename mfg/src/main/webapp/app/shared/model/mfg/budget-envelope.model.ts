import dayjs from 'dayjs';

import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';

export interface IBudgetEnvelope {
  id?: number;
  userKey?: string;
  category?: keyof typeof OfferCategory;
  periodStart?: dayjs.Dayjs;
  periodEnd?: dayjs.Dayjs;
  amount?: number;
}

export const defaultValue: Readonly<IBudgetEnvelope> = {};
