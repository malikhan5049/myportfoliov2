import dayjs from 'dayjs';

import { CommitmentKind } from 'app/shared/model/enumerations/commitment-kind.model';

export interface ICommitment {
  id?: number;
  userKey?: string;
  kind?: keyof typeof CommitmentKind;
  status?: string | null;
  startsAt?: dayjs.Dayjs | null;
  deadline?: dayjs.Dayjs | null;
  city?: string | null;
  budgetAmount?: number | null;
}

export const defaultValue: Readonly<ICommitment> = {};
