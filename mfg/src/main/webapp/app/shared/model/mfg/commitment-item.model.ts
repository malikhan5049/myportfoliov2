import dayjs from 'dayjs';

import { ICommitment } from 'app/shared/model/mfg/commitment.model';
import { IOffer } from 'app/shared/model/mfg/offer.model';

export interface ICommitmentItem {
  id?: number;
  plannedAmount?: number | null;
  outcome?: string | null;
  resolvedAt?: dayjs.Dayjs | null;
  commitment?: ICommitment;
  offer?: IOffer | null;
}

export const defaultValue: Readonly<ICommitmentItem> = {};
