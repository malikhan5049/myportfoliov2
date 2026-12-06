# Landing App-Card Ordering Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Order the gateway landing page's app cards by running status (UP → DOWN → NOT_RUNNING → unknown), then newest `addedDate` first within each group.

**Architecture:** One pure helper sorts the cards already loaded by the feed; `landing.tsx` applies it to the existing `visibleCards` filter at its single insertion point. No backend, fetch, or pagination changes. While the status fetch is pending, every card ranks as unknown, so the feed keeps its current date order and settles once statuses arrive.

**Tech Stack:** React 19, TypeScript, Vitest 5 (`happy-dom`), dayjs, `@testing-library/react`.

**Spec:** `docs/superpowers/specs/2026-12-06-landing-app-card-ordering-design.md`

## Global Constraints

- Work in the existing worktree on the current branch (`test/payments-skill-validation`); do not switch branches or touch the three unrelated modified files (`docs/superpowers/retrospectives*.md`, `package.json`).
- Run npm only from the repo root; never a system binary.
- Status values are exactly `'UP' | 'DOWN' | 'NOT_RUNNING'` (plus `undefined`); `addedDate` is a `dayjs.Dayjs | undefined`.
- Sort is stable and must not mutate its input array.
- Frontend unit tests use Vitest (`npm run vitest --workspace gateway -- run <path>`), not Jest.
- No new dependencies.

## Review Focus

- A card with **no `addedDate`** must not throw and must sort as oldest within its status group.
- A card with **no `serviceKey`** (status `undefined`) must land in the unknown group, last, even when it is the newest card.
- A **failed/`null` status feed** must degrade to plain `addedDate` order, not to an arbitrary or broken order.
- **Tied rank and date** must preserve input order (stable sort), so the server's order is stable on reload.
- Sorting is applied **after** filtering; hidden classifications and the search query must keep working unchanged (existing landing filter tests must stay green in Task 2 Step 4).

---

### Task 1: Pure status-then-date sorter

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/card-sort.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/card-sort.spec.ts`

**Interfaces:**
- Consumes: `serviceStatusFor(card, statuses)` and types `ServiceAvailability`, `ServiceStatusMap` from `./use-service-status`.
- Produces: `sortCardsByStatusThenDate(cards: readonly IAppCard[], statuses: ServiceStatusMap | null | undefined): IAppCard[]` — returns a new sorted array.

- [ ] **Step 1: Write the failing test**

Create `gateway/src/main/webapp/app/modules/landing/card-sort.spec.ts`:

```ts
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
      card(1, undefined, '2026-01-05'),
      card(2, 'payments', '2026-01-06'),
      card(3, 'store', '2026-01-04'),
      card(4, 'blog', '2026-01-01'),
    ];

    expect(ids(sortCardsByStatusThenDate(cards, statuses))).toEqual([4, 3, 2, 1]);
  });

  it('orders newest addedDate first within a status group', () => {
    const cards = [card(1, 'blog', '2026-01-01'), card(2, 'store', '2026-01-03'), card(3, 'orders', '2026-01-02')];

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

    sortCardsByStatusThenDate(cards, statuses);

    expect(ids(cards)).toEqual(before);
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run vitest --workspace gateway -- run app/modules/landing/card-sort.spec.ts`
Expected: FAIL — cannot resolve `./card-sort` (module does not exist yet).

- [ ] **Step 3: Implement `sortCardsByStatusThenDate` in `gateway/src/main/webapp/app/modules/landing/card-sort.ts`**

Create the file:

```ts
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
export function sortCardsByStatusThenDate(
  cards: readonly IAppCard[],
  statuses: ServiceStatusMap | null | undefined,
): IAppCard[] {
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
```

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run vitest --workspace gateway -- run app/modules/landing/card-sort.spec.ts`
Expected: PASS — 6 tests pass.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/card-sort.ts gateway/src/main/webapp/app/modules/landing/card-sort.spec.ts
git commit -m "feat(landing): add status-then-date card sorter"
```

---

### Task 2: Apply the sorter to the landing feed

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.tsx` (imports around line 17; `visibleCards` memo at lines 147–167)
- Test: `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx` (add one test inside the `describe('Landing', { timeout: 20_000 }, ...)` block)

**Interfaces:**
- Consumes: `sortCardsByStatusThenDate` from Task 1.
- Produces: no exported symbols; the landing feed renders cards in the new order.

- [ ] **Step 1: Write the failing test**

Add this test inside the `describe('Landing', { timeout: 20_000 }, () => { ... })` block in `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx`:

```tsx
  it('orders running cards before down, not running, and unknown, newest first', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({
          data: [
            { serviceId: 'blog', status: 'UP' },
            { serviceId: 'store', status: 'DOWN' },
            { serviceId: 'orders', status: 'UP' },
          ],
        });
      }
      if (url.startsWith('api/app-cards')) {
        return Promise.resolve({
          data: [
            { ...buildCard(1, 'Productivity', true), title: 'Silent', serviceKey: null, addedDate: dayjs('2026-03-01') },
            { ...buildCard(2, 'Productivity', true), title: 'Down service', serviceKey: 'store', addedDate: dayjs('2026-02-01') },
            { ...buildCard(3, 'Productivity', true), title: 'Running service', serviceKey: 'blog', addedDate: dayjs('2026-01-01') },
            { ...buildCard(4, 'Productivity', true), title: 'Stopped service', serviceKey: 'payments', addedDate: dayjs('2026-04-01') },
            { ...buildCard(5, 'Productivity', true), title: 'Finance service', serviceKey: 'orders', addedDate: dayjs('2026-05-01') },
          ],
          headers: { 'x-total-count': '5' },
        });
      }
      return Promise.reject(new Error(`unexpected url: ${url}`));
    });

    const { container } = renderLanding();

    await waitFor(() => {
      const titles = [...container.querySelectorAll('[data-cy="appCard"]')].map(
        node => node.querySelector('h3')?.textContent ?? '',
      );
      expect(titles).toEqual(['Finance service', 'Running service', 'Down service', 'Stopped service', 'Silent']);
    });
  });
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run vitest --workspace gateway -- run app/modules/landing/landing.spec.tsx -t "orders running cards"`
Expected: FAIL — rendered titles are still in `addedDate` order (`Silent` first, from the API response order), not status order.

- [ ] **Step 3: Wire the sorter into `landing.tsx`**

Add the import after the existing `useServiceStatus` import (currently line 17):

```ts
import { sortCardsByStatusThenDate } from './card-sort';
```

Replace the `visibleCards` memo with this exact form (the filter body is unchanged; the result is now sorted and `serviceStatuses` is a dependency):

```tsx
  const visibleCards = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const filtered = cards.filter(card => {
      // The stored settings value is trimmed, so an untrimmed classification must be trimmed before
      // comparison or a hidden classification silently keeps its whitespace-padded cards visible.
      const classification = card.classification?.trim();
      if (classification && settings.hiddenClassifications.includes(classification)) {
        return false;
      }
      if (active !== ALL_CLASSIFICATIONS && card.classification !== active) {
        return false;
      }
      if (needle) {
        const haystack = [card.title, card.tags, card.developerName, card.classification].filter(Boolean).join(' ').toLowerCase();
        if (!haystack.includes(needle)) {
          return false;
        }
      }
      return true;
    });
    return sortCardsByStatusThenDate(filtered, serviceStatuses);
  }, [cards, active, query, settings.hiddenClassifications, serviceStatuses]);
```

- [ ] **Step 4: Run the landing suite to verify it passes**

Run: `npm run vitest --workspace gateway -- run app/modules/landing`
Expected: PASS — the new ordering test and all existing landing tests pass.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/landing.tsx gateway/src/main/webapp/app/modules/landing/landing.spec.tsx
git commit -m "feat(landing): order app cards by status then added date"
```

---

## Verification

- [ ] Run `npm run vitest --workspace gateway -- run app/modules/landing` — all landing tests green.
- [ ] Run `npm run prettier:check` from the repo root — formatting clean.

## Notes for the executor

- The card element is `<article data-cy="appCard">`; titles live in `h3.app-card-title`.
- `getMock` is the mocked `axios.get` and is reset in `beforeEach`; override it per-test with `getMock.mockImplementation`.
- `renderLanding()` returns the testing-library result; destructure `container` to inspect DOM order.
- Do **not** stage the pre-existing dirty files (`docs/superpowers/retrospectives*.md`, `package.json`).
