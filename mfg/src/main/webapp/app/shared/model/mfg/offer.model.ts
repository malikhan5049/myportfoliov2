import dayjs from 'dayjs';

import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';
import { OfferChannel } from 'app/shared/model/enumerations/offer-channel.model';
import { OfferCondition } from 'app/shared/model/enumerations/offer-condition.model';
import { OfferConfidence } from 'app/shared/model/enumerations/offer-confidence.model';
import { OfferStatus } from 'app/shared/model/enumerations/offer-status.model';
import { SourceTier } from 'app/shared/model/enumerations/source-tier.model';
import { IBranch } from 'app/shared/model/mfg/branch.model';
import { IMerchant } from 'app/shared/model/mfg/merchant.model';

export interface IOffer {
  id?: number;
  offerKey?: string;
  titleEn?: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  channel?: keyof typeof OfferChannel;
  category?: keyof typeof OfferCategory;
  condition?: keyof typeof OfferCondition | null;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  externalId?: string | null;
  status?: keyof typeof OfferStatus;
  sourceTier?: keyof typeof SourceTier;
  sourceUrl?: string;
  lastVerifiedAt?: dayjs.Dayjs;
  confidence?: keyof typeof OfferConfidence | null;
  deepLink?: string | null;
  flyerUrl?: string | null;
  flyerPages?: number | null;
  merchant?: IMerchant;
  branch?: IBranch | null;
}

export const defaultValue: Readonly<IOffer> = {};
