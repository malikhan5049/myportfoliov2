import dayjs from 'dayjs';

export interface IUsageEvent {
  id?: number;
  feature?: string;
  costUnits?: number;
  occurredAt?: dayjs.Dayjs;
}

export const defaultValue: Readonly<IUsageEvent> = {};
