import dayjs, { type Dayjs } from 'dayjs';

export const CALENDAR_DEFAULT_RADIUS_KM = 50;
export const CALENDAR_MIN_RADIUS_KM = 1;
export const CALENDAR_MAX_RADIUS_KM = 50;

const RIYADH_TIME_ZONE = 'Asia/Riyadh';

export interface CalendarDay {
  date: string;
  dayOfMonth: number;
  inMonth: boolean;
}

export const formatMonthKey = (date: Dayjs): string => date.format('YYYY-MM');

export const currentMonthKey = (now: Date = new Date()): string => {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: RIYADH_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(now);
  const year = parts.find(part => part.type === 'year')?.value ?? String(now.getFullYear());
  const month = parts.find(part => part.type === 'month')?.value ?? String(now.getMonth() + 1).padStart(2, '0');
  return formatMonthKey(dayjs(`${year}-${month}-01`));
};

export const clampCalendarRadiusKm = (km: number): number => {
  if (!Number.isFinite(km)) {
    return CALENDAR_DEFAULT_RADIUS_KM;
  }
  return Math.min(CALENDAR_MAX_RADIUS_KM, Math.max(CALENDAR_MIN_RADIUS_KM, km));
};

export const monthIsoRange = (month: string): { from: string; to: string } => {
  const first = dayjs(`${month}-01`);
  return {
    from: first.startOf('month').format('YYYY-MM-DD'),
    to: first.endOf('month').format('YYYY-MM-DD'),
  };
};

export const buildMonthGrid = (month: string): CalendarDay[][] => {
  const first = dayjs(`${month}-01`);
  const gridStart = first.subtract(first.day(), 'day');
  const weeks: CalendarDay[][] = [];
  for (let week = 0; week < 6; week += 1) {
    const days: CalendarDay[] = [];
    for (let dayOfWeek = 0; dayOfWeek < 7; dayOfWeek += 1) {
      const current = gridStart.add(week * 7 + dayOfWeek, 'day');
      days.push({
        date: current.format('YYYY-MM-DD'),
        dayOfMonth: current.date(),
        inMonth: current.format('YYYY-MM') === month,
      });
    }
    weeks.push(days);
  }
  return weeks;
};
