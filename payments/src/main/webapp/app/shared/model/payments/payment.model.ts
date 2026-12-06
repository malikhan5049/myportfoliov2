import dayjs from 'dayjs';

import { PaymentStatus } from 'app/shared/model/enumerations/payment-status.model';

export interface IPayment {
  id?: number;
  reference?: string;
  amount?: number;
  currency?: string;
  status?: keyof typeof PaymentStatus;
  createdAt?: dayjs.Dayjs;
}

export const defaultValue: Readonly<IPayment> = {};
