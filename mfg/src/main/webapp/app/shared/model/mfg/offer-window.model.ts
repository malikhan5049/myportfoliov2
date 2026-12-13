import dayjs from 'dayjs';

import { IOffer } from 'app/shared/model/mfg/offer.model';

export interface IOfferWindow {
  id?: number;
  validFrom?: dayjs.Dayjs | null;
  validTo?: dayjs.Dayjs | null;
  daysOfWeek?: string | null;
  startTime?: string | null;
  endTime?: string | null;
  timezone?: string | null;
  offer?: IOffer;
}

export const defaultValue: Readonly<IOfferWindow> = {};
