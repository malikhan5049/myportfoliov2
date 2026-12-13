import dayjs from 'dayjs';

import { IMerchant } from 'app/shared/model/mfg/merchant.model';

export interface IBranch {
  id?: number;
  addressEn?: string | null;
  addressAr?: string | null;
  city?: string;
  latitude?: number;
  longitude?: number;
  placeId?: string | null;
  hours?: string | null;
  verifiedAt?: dayjs.Dayjs | null;
  merchant?: IMerchant;
}

export const defaultValue: Readonly<IBranch> = {};
