import dayjs from 'dayjs';

export interface ISaleSeason {
  id?: number;
  key?: string;
  nameEn?: string | null;
  nameAr?: string | null;
  startDate?: dayjs.Dayjs | null;
  endDate?: dayjs.Dayjs | null;
  region?: string | null;
}

export const defaultValue: Readonly<ISaleSeason> = {};
