import dayjs from 'dayjs';

import { InvoiceStatus } from 'app/shared/model/enumerations/invoice-status.model';

export interface IInvoice {
  id?: number;
  invoiceNumber?: string;
  invoiceDate?: dayjs.Dayjs;
  dueDate?: dayjs.Dayjs | null;
  amount?: number;
  status?: keyof typeof InvoiceStatus;
}

export const defaultValue: Readonly<IInvoice> = {};
