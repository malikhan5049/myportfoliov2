import dayjs from 'dayjs';

import { SavingsGrade } from 'app/shared/model/enumerations/savings-grade.model';
import { ICommitmentItem } from 'app/shared/model/mfg/commitment-item.model';
import { IOffer } from 'app/shared/model/mfg/offer.model';

export interface ISavingsEvent {
  id?: number;
  userKey?: string;
  amount?: number;
  grade?: keyof typeof SavingsGrade;
  evidenceRef?: string | null;
  occurredAt?: dayjs.Dayjs;
  commitmentItem?: ICommitmentItem | null;
  offer?: IOffer | null;
}

export const defaultValue: Readonly<ISavingsEvent> = {};
