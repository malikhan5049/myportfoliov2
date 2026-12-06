import dayjs from 'dayjs';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { serviceStatusFor, type ServiceAvailability, type ServiceStatusMap } from './use-service-status';

const STATUS_RANK: Record<ServiceAvailability, number> = {
  UP: 0,
  DOWN: 1,
  NOT_RUNNING: 2,
};

const UNKNOWN_RANK = 3;

function rankFor(card: IAppCard, statuses: ServiceStatusMap | null | undefined): number {
  const status = serviceStatusFor(card, statuses);
  return status ? STATUS_RANK[status] : UNKNOWN_RANK;
}

function addedTime(card: IAppCard): number {
  if (!card.addedDate) {
    return Number.NEGATIVE_INFINITY;
  }
  const parsed = dayjs(card.addedDate);
  return parsed.isValid() ? parsed.valueOf() : Number.NEGATIVE_INFINITY;
}

/**
 * Orders cards by running status (UP, DOWN, NOT_RUNNING, unknown) and then newest `addedDate` first.
 * Returns a new array; ties keep their input order via the engine's stable sort.
 */
export function sortCardsByStatusThenDate(cards: readonly IAppCard[], statuses: ServiceStatusMap | null | undefined): IAppCard[] {
  return [...cards].sort((left, right) => {
    const rankDelta = rankFor(left, statuses) - rankFor(right, statuses);
    if (rankDelta !== 0) {
      return rankDelta;
    }
    const leftTime = addedTime(left);
    const rightTime = addedTime(right);
    if (leftTime === rightTime) {
      return 0;
    }
    return rightTime - leftTime;
  });
}
