import dayjs from 'dayjs';

import { OrderStatus } from 'app/shared/model/enumerations/order-status.model';

export interface IOrder {
  id?: number;
  orderNumber?: string;
  orderDate?: dayjs.Dayjs;
  totalAmount?: number;
  status?: keyof typeof OrderStatus;
}

export const defaultValue: Readonly<IOrder> = {};
