import { describe, expect, it } from 'vitest';
import dayjs from 'dayjs';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { sortCardsByStatusThenDate } from './card-sort';
import type { ServiceStatusMap } from './use-service-status';

const card = (id: number, serviceKey?: string, addedDate?: string): IAppCard => ({
  id,
  title: `Service ${id}`,
  serviceKey: serviceKey ?? null,
  addedDate: addedDate ? dayjs(addedDate) : undefined,
});

const ids = (cards: IAppCard[]): Array<number | undefined> => cards.map(item => item.id);

const statuses: ServiceStatusMap = { blog: 'UP', store: 'DOWN', orders: 'UP' };

describe('sortCardsByStatusThenDate', () => {
  it('orders UP, then DOWN, then NOT_RUNNING, then unknown', () => {
    const cards = [
      card(1, undefined, '2026-01-06'),
      // `payments` is absent from `statuses`, so this resolves to NOT_RUNNING; its older date
      // makes rank beat date against the unknown card below.
      card(2, 'payments', '2026-01-05'),
      card(3, 'store', '2026-01-04'),
      card(4, 'blog', '2026-01-01'),
    ];

    expect(ids(sortCardsByStatusThenDate(cards, statuses))).toEqual([4, 3, 2, 1]);
  });

  it('orders newest addedDate first within a status group', () => {
    const cards = [card(1, 'blog', '2026-01-01'), card(2, 'orders', '2026-01-03'), card(3, 'orders', '2026-01-02')];

    expect(ids(sortCardsByStatusThenDate(cards, statuses))).toEqual([2, 3, 1]);
  });

  it('falls back to newest-first addedDate when statuses are null', () => {
    const cards = [card(1, 'blog', '2026-01-01'), card(2, 'store', '2026-03-01'), card(3, 'orders', '2026-02-01')];

    expect(ids(sortCardsByStatusThenDate(cards, null))).toEqual([2, 3, 1]);
  });

  it('sorts a card without addedDate after dated cards of the same status', () => {
    const cards = [card(1, 'blog', undefined), card(2, 'blog', '2026-01-01')];

    expect(ids(sortCardsByStatusThenDate(cards, statuses))).toEqual([2, 1]);
  });

  it('keeps input order for cards with the same status and date', () => {
    const cards = [card(7, 'blog', '2026-01-01'), card(8, 'orders', '2026-01-01')];

    expect(ids(sortCardsByStatusThenDate(cards, statuses))).toEqual([7, 8]);
  });

  it('does not mutate the input array', () => {
    const cards = [card(1, 'store', '2026-01-01'), card(2, 'blog', '2026-01-02')];
    const before = ids(cards);

    const result = sortCardsByStatusThenDate(cards, statuses);

    expect(result).not.toBe(cards);
    expect(ids(cards)).toEqual(before);
  });
});
