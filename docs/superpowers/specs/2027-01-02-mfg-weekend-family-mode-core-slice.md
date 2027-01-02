# MFG Weekend Family Mode — backend core slice (issue #116)

Date: 2027-01-02. Scope: request-scoped backend core slice in `mfg` that generates 2–3 geographically clustered
weekend outing plans from live verified offers. No Liquibase migration, no JDL change, no server-side persistence.

## Endpoint

Public, anonymous `GET /api/offers/weekend-plans` (added to `SecurityConfiguration.PUBLIC_GET_PATTERNS`; non-GET
verbs remain behind the admin `/api/offers/**` pin). Thin `WeekendPlanResource` delegates to
`WeekendPlanService`. Gateway path: `/services/mfg/api/offers/weekend-plans`.

Query parameters (all optional except `lat`/`lon`):

| Param                      | Default                                              | Rules                                                                                                                                                    |
| -------------------------- | ---------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `lat`                      | required                                             | finite, -90..90                                                                                                                                          |
| `lon`                      | required                                             | finite, -180..180                                                                                                                                        |
| `radiusKm`                 | 10                                                   | clamped 1..50 (consistent with #115)                                                                                                                     |
| `windowStart`, `windowEnd` | current/upcoming Friday 00:00 UTC → Sunday 00:00 UTC | ISO-8601 Instant; must be provided together; `windowEnd > windowStart` else 400                                                                          |
| `categories`               | all five                                             | repeatable or comma-separated; `DINING, KIDS, CINEMA, SHOPPING, PARKS`; unknown → 400; `CAR_WASH`/`CARWASH`/`GROCERIES`/`GROCERY` → 400 (excluded in v1) |
| `planCount`                | 3                                                    | clamped 2..3                                                                                                                                             |
| `stopsPerPlan`             | 3                                                    | clamped 2..4                                                                                                                                             |
| `budget`                   | none                                                 | BigDecimal >= 0 else 400                                                                                                                                 |
| `familySize`               | none                                                 | int >= 1 else 400                                                                                                                                        |
| `kidsAgeBands`             | none                                                 | repeatable/comma `AGE_0_3, AGE_4_7, AGE_8_12, AGE_13_PLUS`; unknown → 400                                                                                |

Response: `WeekendPlanResponse` with `generatedAt`, `windowStart`, `windowEnd`, `radiusKm`, `categories`,
`missingCategories`, echoed `budget`/`withinBudget`/`familySize`/`kidsAgeBands`, and `plans` (each with `planNumber`,
ordered `stops`, totals, completeness flags, `withinBudget`, `currency`). Stop fields include offer/merchant/branch
identity, coordinates, distances, validity dates, `expiresDuringWindow`, `lastVerifiedAt`, `sourceUrl`, `deepLink`,
estimated cost/saving/currency, eligibility fields, and stacking metadata (`stackable`, `stackingNote`,
`stackingNoteCode`, `stackedOfferKeys`). Empty or insufficient candidates still return HTTP 200 with empty/fewer
plans and `missingCategories` populated.

## Owner defaults

- 2–3 plans (default 3), each 2–4 stops (default 3); fewer stops/plans only when live candidates are insufficient.
- Radius default 10 km, max 50 km, clamped 1..50.
- v1 categories: DINING, KIDS (kids play/activities), CINEMA, SHOPPING, PARKS. Car wash and groceries are excluded
  in v1 and rejected as 400.
- Family profile is request-scoped only: `familySize` and `kidsAgeBands` are echoed in response metadata; there is
  no server-side account storage (the frontend remembers inputs locally). Legacy acceptance items such as server-side
  profile storage, swapping a stop and sharing a plan are deferred/request-scoped.
- Default weekend window: current/upcoming Friday 00:00 UTC through Sunday 00:00 UTC (Friday and Saturday).
- Live pipeline: candidates come from `OfferSearchService.search` (ACTIVE + `source_url` + freshness TTL + expiry +
  market + taxonomy/eligibility), limit 200, radius `radiusKm * 1000`. Offers without finite branch/business
  coordinates cannot be itinerary stops and are excluded (online-only offers are not clustered).
- Window validity: offers with `validTo` before the window end are excluded, as are offers starting at/after the
  window end; offers whose validity ends inside the window are kept and labelled `expiresDuringWindow=true`.
  `offer_window` rows are batch-read by `WeekendOfferWindowRepository` and evaluated by the pure
  `WeekendWindowEvaluator` (day-of-week list, local time range in the window timezone defaulting to `Asia/Riyadh`,
  date range); offers with no window rows are valid across the window (consistent with `EXPIRY_FILTER`).
- Prices are never invented: `estimatedCost` is the stored `price` or null. `estimatedSaving` is computed only from
  known stored values (`originalPrice - price`, `PERCENT` of price × benefit value / 100, or `FIXED_AMOUNT` benefit
  value), labelled as an estimate. Totals sum known values and carry `costComplete`/`savingComplete`; a plan is
  `withinBudget` only when a budget is supplied and `costComplete` is true (otherwise null). Top-level `withinBudget`
  is true when at least one determinate plan fits, false when determinate plans all exceed, else null.

## Category mapping

| Weekend category | Taxonomy DOMAIN codes                                                                            | Legacy fallback (terms absent)            |
| ---------------- | ------------------------------------------------------------------------------------------------ | ----------------------------------------- |
| DINING           | `food_drink.dining`, `food_drink.cafe`                                                           | `DINING`                                  |
| KIDS             | `education_family.kids_activities`, `education_family.family_services`, `shopping.kids_products` | `FAMILY`, `EDUCATION`                     |
| CINEMA           | `entertainment.cinema`                                                                           | `ENTERTAINMENT` (text not park-like)      |
| SHOPPING         | `shopping.*` subtree (`shopping.general` parent expands to descendants)                          | `SHOPPING`                                |
| PARKS            | `entertainment.attractions` (closest existing term; no dedicated park slug in v1 taxonomy)       | `ENTERTAINMENT` with park/attraction text |

Classification precedence is declaration order (DINING, KIDS, CINEMA, SHOPPING, PARKS). Offers with taxonomy terms
but no weekend match, and legacy categories outside the table (including groceries and automotive), are excluded.

## Stacking policy

Default: at most one offer per stop. Offers are grouped by weekend category + merchant + branch (branch when
present). Stacking is allowed only when the offers' own terms text (title/summary/eligibility, English or Arabic)
explicitly allows it (`stack`, `stackable`, `combine`, `combinable`, `قابل للجمع`, `يجمع`, `جمع العروض`) and does
not contain an explicit denial (`cannot be combined`, `not stackable`, `غير قابل للجمع`, …). Otherwise the best
single saving is kept with `stackingNoteCode=CANNOT_COMBINE_BEST_SINGLE` and note
`Cannot combine — best single saving shown`. Explicitly stackable pairs combine savings (capped at the primary
offer's known cost) with `stackable=true`, `stackingNoteCode=CAN_COMBINE`, and `stackedOfferKeys` listing the
additional combined offer keys (excluding primary). A single offer has `stackingNoteCode=SINGLE_OFFER`,
`stackable=false`, null note.

## Clustering and ordering

Pure deterministic `WeekendPlanGenerator`: candidate seeds are evaluated greedily, adding up to `stopsPerPlan`
distinct-category stops within `min(radiusKm * 1000, 5000)` metres of the cluster centroid; the cluster with the most
stops wins (tie-break: total saving desc, user distance asc, seed rank). Selected offer keys are marked used globally
so plans differ and no offer repeats. Stops are ordered by brute-force path minimisation from the user's location
(≤4 stops, deterministic offer-id tie-break); `totalDistanceMetres` sums user→first + consecutive Haversine legs.
`distanceFromPreviousStopMetres` is null for the first stop.

## Tests

Unit tests (no Docker): `WeekendCoreTest` and `WeekendPlanServiceTest` under
`mfg/src/test/java/com/okta/developer/mfg/service/weekend/`.
