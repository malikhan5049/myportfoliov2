# Landing app-card ordering by status, then added date

## Intent

On the gateway landing page ("Service catalog"), surface services that are running
ahead of ones that are down or not running, so a visitor sees healthy services
first. Within each status group, show the newest cards first.

Final order: **UP → DOWN → NOT_RUNNING → unknown**, and within each group
`addedDate` newest-first.

## Goals

- Order the cards: status rank first, then `addedDate` descending.
- Keep the existing infinite-scroll feed and single status fetch; no new requests.
- Avoid a flash of wrong order while the status fetch is in flight.
- Leave search and classification filtering behavior unchanged.

## Non-goals

- No backend or API change; no change to how status is obtained.
- No guarantee of global ordering across pages that have not loaded yet.
- No change to status badges, labels, or card content.

## Anti-goals

- Do not eager-load all pages or replace server-driven pagination.
- Do not alter widget-placement semantics beyond the documented slot behavior.

## Constraints (current code)

- `IAppCard` (`shared/model/app-card.model.ts`) has `addedDate?: dayjs.Dayjs` and
  `serviceKey?: string | null`. `addedDate` is the only creation timestamp.
- Status comes from `useServiceStatus()` (`modules/landing/use-service-status.ts`):
  a single `GET api/gateway/service-status` on mount returning
  `Record<lowercased serviceId, 'UP' | 'DOWN'> | null`.
- `serviceStatusFor(card, statuses)` returns `'UP' | 'DOWN' | 'NOT_RUNNING' | undefined`
  (`undefined` when there is no `serviceKey` or the feed is null/failed).
- The single insertion point is the `visibleCards` `useMemo` in
  `modules/landing/landing.tsx`, whose output flows to `WidgetBoard` → `AppCardGrid`.
- The feed requests 12 cards per page, server-sorted `addedDate,desc`, and appends
  pages via infinite scroll (`mergeCards`). `Array.prototype.sort` is stable.
- Widget placements are numeric slots; sorting changes which card occupies a slot.
  Accepted: widgets stay on their slot, as they already do.

## Approaches considered

- **A — Client-side sort of loaded cards (chosen).** One pure helper applied to
  `visibleCards`. Small, low-risk, no fetch/pagination change. Correct for every
  card currently loaded; the top of the list is always right.
- **B — Fetch all, sort, paginate client-side.** Globally correct, but replaces
  server-driven infinite scroll and enlarges the change and test surface.
  Rejected as out of proportion to a display tweak.
- **C — Backend returns cards pre-sorted by status+date.** Correct with pagination
  but requires the app-cards endpoint to consult live service status. Rejected as
  a cross-cutting backend change for a visual ordering request.

## Design

- Add a pure, exported helper `sortCardsByStatusThenDate(cards, statuses)`:
  - Rank: `UP = 0`, `DOWN = 1`, `NOT_RUNNING = 2`, `undefined = 3`.
  - Sort stable: rank ascending, then `addedDate` descending.
  - Missing/invalid `addedDate` is treated as oldest (sorts after dated cards of the
    same rank) and never throws.
  - Ties keep their existing relative order (stable sort).
- In `landing.tsx`, apply the helper to the filtered result of the `visibleCards`
  memo, and add `serviceStatuses` to that memo's dependency array.
- Filtering (`query`, `active`, `hiddenClassifications`) still runs before the sort.

## Behavior

- While `statuses` is `null` (fetch pending or failed), every card ranks as unknown,
  so it falls back to `addedDate` order — matching the current experience, no flash.
- When statuses resolve, cards regroup into UP → DOWN → NOT_RUNNING → unknown.
- As each infinite-scroll page loads, the accumulated set is re-sorted; a newly
  loaded running card rises into the running group. Cards may visibly re-order at
  that moment by design.

## Testing

- Unit-test the helper: each rank ordering, newest-first within a rank, missing date
  placement, `null` statuses → pure date order, and stability/tie behavior.
- Component test in `landing.spec.tsx`: with mocked `api/gateway/service-status`,
  the rendered order is UP before DOWN before NOT_RUNNING before unknown, newest
  first within each group.
- Existing landing tests stay green.

## Left to the builder

- Exact module for the helper (`use-service-status.ts` vs a small `card-sort.ts`) and
  whether to memoize the sort separately from the filter.
- Test file placement following existing landing test conventions.
