# mfg `/plan` page UX design

- Issue: [#82](https://github.com/malikhan5049/myportfoliov2/issues/82)
- Date: 2026-12-26
- Status: Approved — owner accepted the drafted intake defaults ("go with defaults")

## Intent and why

`/plan` (gateway route `/mfg/plan`, standalone `localhost:9005/plan`) is where a
consumer sees their savings ledger, credits and commitments. Today it renders
bare semantic HTML: raw enums (`PLAN`, `OPEN`, `SELF_REPORTED`), raw ISO
timestamps, unformatted amounts, repeated unlabeled `Amount` inputs and native
buttons with no hierarchy. It is functionally present but hard to scan, trust
or act on; under the legacy fixed top navbar the heading is also clipped.

This design makes `/plan` a clear, polished, responsive plan view **without
changing backend or Redux contracts**.

## Goals

- Clear hierarchy and responsive card layout for header, ledger summary,
  credits, savings events and commitments.
- Human-friendly formatting: SAR currency amounts via `Intl.NumberFormat(locale)`,
  readable dayjs dates, translated kind/status/grade/outcome labels and badges.
- Distinct commitment cards with a labeled amount input and clear
  Used / Not used / Lapsed actions, visible current state and feedback.
- Complete `en` + `ar-ly` copy; RTL-safe CSS; works in light/dark and inside the
  gateway shell or standalone.
- Preserve existing API calls, Redux slice behaviour and e2e selectors.

## Non-goals / anti-goals

- No backend/API changes; only add optional `title` to the frontend
  `CommitmentView` type (the backend already returns it).
- No changes to calendar, browse, home, header, footer or landing pages.
- No new flows (no confirm modals, no new pages) and no design-system rewrite.
- Do not leave raw machine values visible to users, or hide existing actions.

## Constraints

- React + Redux Toolkit + `react-jhipster` translations + Bootstrap 5.3 /
  react-bootstrap; SCSS partials imported by module entries (`browse.scss`,
  `calendar.scss` pattern).
- Design tokens from `app.scss` (`--app-surface`, `--app-outline`,
  `--app-card-shadow`, `--app-surface-raised`, `--app-surface-hover`,
  `--app-heading-gradient`) are not guaranteed in the gateway shell; always
  provide `var(--bs-…)` or literal fallbacks.
- Amounts are SAR (seed offer/membership data is SAR; ledger has no currency
  field). Backend emits amounts with 2 decimals.
- Date formatting uses `dayjs` (already configured with `ar-ly` locale in
  `app/config/dayjs.ts`).
- i18n: new keys go in `mfg/src/main/webapp/i18n/en/mfgPlan.json` and
  `ar-ly/mfgPlan.json` with identical key sets (enforced by
  `plan-core.spec.ts`); Arabic values must be real translations.
- Tests: Vitest + Testing Library (happy-dom, no jest-dom), no `user-event`;
  Cypress `plan.cy.ts` depends on `data-cy` selectors and plain-digit amounts.
- Uncommitted header/home work in this worktree belongs to another task: leave
  it untouched and stage only files listed in this plan.

## Design

### Layout

Top-to-bottom inside `.plan-page` (max-width ~1100px, centered, responsive
padding):

1. **Page header** — `h1` "Your plan", subtitle "Savings, credits and
   commitments in one place."
2. **Feedback states** — loading state with spinner + text
   (`data-cy="plan-loading"`); error alert (`role="alert"`, `data-cy="plan-error"`)
   with Retry button (`data-cy="plan-retry"`); sign-in callout
   (`data-cy="plan-sign-in"`).
3. **Ledger** (authenticated with ledger loaded; `section[data-cy="ledger"]`):
   - Summary grid (`plan-summary-grid`): a highlighted **Total saved** stat
     (`data-cy="ledger-total"`, text from `mfgPlan.ledger.total` with formatted
     amount) and a **Credits** stat (`data-cy="ledger-credits"`) listing
     `mfgPlan.ledger.mapCredits` / `routeCredits`.
   - **Savings events** panel: `ul[data-cy="ledger-events"]` of rows
     (`li[data-cy="ledger-event-{id}"]`) showing formatted amount, translated
     grade badge (`Verified` / `Self-reported`), and formatted date `<time>`;
     empty state `p[data-cy="ledger-empty"]`.
4. **Commitments** (`section[data-cy="commitments"]`):
   - Section heading + subtitle.
   - Empty state `p[data-cy="commitments-empty"]`.
   - Grid of commitment cards (`article[data-cy="commitment-{id}"]`): title
     (`commitment.title` trimmed if present, else translated kind label), status
     badge (and kind badge when a title is shown), meta chips for city, budget,
     starts-at, deadline when present; items list; per-item row
     `li[data-cy="plan-item-{id}"]` with `data-outcome` when resolved.
   - Unresolved item (authenticated): planned-amount hint, labeled number input
     (`data-cy="confirm-amount-{id}"`, label linked via `htmlFor`), and buttons
     `confirm-used-{id}` (primary), `confirm-not-used-{id}` (outline secondary),
     `confirm-lapsed-{id}` (outline danger). Used stays disabled unless the
     amount is a finite number > 0; all buttons disable while that item is
     confirming.
   - Resolved item: planned-amount hint + confirmed outcome badge
     (`mfgPlan.item.confirmedUsed/NotUsed/Lapsed`, `data-outcome` set).
   - Unresolved item (anonymous): planned-amount hint + "Sign in to confirm"
     (`mfgPlan.item.unavailable`), no input or buttons.

### Formatting and labels

`app/modules/plan/plan-format.ts` holds pure helpers:

- `formatAmount(amount, locale='en')` — `Intl.NumberFormat(locale, { style:
'currency', currency: 'SAR', minimumFractionDigits: 2,
maximumFractionDigits: 2 }).format(Number(amount ?? 0))`.
- `formatDateTime(value, locale='en')` — `''` for null/empty/invalid; otherwise
  `dayjs(value).locale(locale).format('D MMM YYYY, HH:mm')`.
- `commitmentKindKey(kind)` — `PLAN|OCCASION|WATCH` →
  `mfgPlan.commitment.kind.<KIND>`; otherwise `undefined`.
- `commitmentStatusKey(status)` — `ACTIVE|OPEN|DRAFT` →
  `mfgPlan.commitment.status.<STATUS>`; otherwise `undefined`.
- `savingsGradeKey(grade)` — `VERIFIED|SELF_REPORTED` →
  `mfgPlan.ledger.grade.<GRADE>`; otherwise `undefined`.
- `outcomeLabelKey(outcome)` — `USED` → `mfgPlan.item.confirmedUsed`,
  `NOT_USED` → `mfgPlan.item.confirmedNotUsed`, `LAPSED` →
  `mfgPlan.item.confirmedLapsed`.

Unknown enum values fall back to the raw value rather than rendering empty.
Resolved outcome badges: USED = success, NOT_USED = neutral, LAPSED = danger.
Grade badges: VERIFIED = success, SELF_REPORTED = neutral.

### New i18n keys (`mfgPlan`, added to both locales)

| Key                          | en                                                          | ar-ly                                       |
| ---------------------------- | ----------------------------------------------------------- | ------------------------------------------- |
| `subtitle`                   | Savings, credits and commitments in one place.              | مدخراتك واعتماداتك والتزاماتك في مكان واحد. |
| `ledger.grade.VERIFIED`      | Verified                                                    | موثّق                                       |
| `ledger.grade.SELF_REPORTED` | Self-reported                                               | مُبلَّغ ذاتيًا                              |
| `commitments.subtitle`       | Confirm what you used to keep your savings ledger accurate. | أكّد ما استخدمته ليبقى سجل مدخراتك دقيقًا.  |
| `commitments.budget`         | Budget: {{amount}}                                          | الميزانية: {{amount}}                       |
| `commitments.deadline`       | Deadline: {{date}}                                          | الموعد النهائي: {{date}}                    |
| `commitments.startsAt`       | Starts: {{date}}                                            | يبدأ في: {{date}}                           |
| `commitments.noItems`        | No items in this commitment.                                | لا توجد عناصر في هذا الالتزام.              |
| `commitment.kind.PLAN`       | Planned offer                                               | عرض مخطط                                    |
| `commitment.kind.OCCASION`   | Occasion                                                    | مناسبة                                      |
| `commitment.kind.WATCH`      | Watch                                                       | مراقبة                                      |
| `commitment.status.ACTIVE`   | Active                                                      | نشط                                         |
| `commitment.status.OPEN`     | Open                                                        | مفتوح                                       |
| `commitment.status.DRAFT`    | Draft                                                       | مسودة                                       |
| `item.amountLabel` (updated) | Amount spent                                                | المبلغ المستخدم                             |
| `item.plannedAmount`         | Planned: {{amount}}                                         | المخطط: {{amount}}                          |

Existing keys (including pinned `ledger.total`, `mapCredits`, `routeCredits`,
`confirmedUsed` etc.) keep their names/placeholders. `ledger.total` stays
"Total saved: {{amount}}" with the formatted amount interpolated.

### Styling (`app/modules/plan/plan.scss`)

- Imported from `plan.tsx`; outer module wrapper uses `plan-module` so
  `.plan-page` padding is not doubled.
- Uses existing design tokens with fallbacks (`var(--app-surface, var(--bs-body-bg))`
  etc.) and Bootstrap subtle badge variables (`--bs-success-bg-subtle` …) for
  theme-aware badges.
- Logical properties (`padding-inline`, `margin-inline`, `text-align: start/end`)
  for RTL safety.
- Grid summary (`repeat(auto-fit, minmax(230px, 1fr))`), card surfaces with
  1rem radius, `font-variant-numeric: tabular-nums` for money, wrapping action
  rows, single-column collapse below 576px, hover only under
  `@media (hover: hover)`, visible `:focus-visible` outlines, and
  `prefers-reduced-motion` transition reset.
- Legacy clearance: `.app-container:has(.jh-navbar.fixed-top) .plan-page` adds
  top padding so the page clears the old fixed top navbar; the new left-rail
  header is unaffected.

### File map

- New: `mfg/src/main/webapp/app/modules/plan/plan-format.ts` + `.spec.ts`
- New: `mfg/src/main/webapp/app/modules/plan/components/PlanItemRow.tsx`
- New: `mfg/src/main/webapp/app/modules/plan/components/CommitmentCard.tsx`
- New: `mfg/src/main/webapp/app/modules/plan/plan.scss` + `plan-styles.spec.ts`
- Modify: `plan.tsx`, `api/plan-api.ts`, `components/PlanPage.tsx`,
  `components/PlanPage.spec.tsx`, both `i18n/*/mfgPlan.json`

## Review focus

1. Null/absent optional fields (title, city, budget, startsAt, deadline,
   plannedAmount, empty events/commitments) — no `null`, `NaN`, `Invalid Date`
   or empty gaps.
2. Unknown enum values from future backend data — fallback to raw label, page
   still renders.
3. Long titles/cities and large amounts on narrow screens and RTL — wrapping,
   no horizontal overflow, buttons/inputs stack.
4. Confirm edge cases — non-positive amount keeps Used disabled; failure shows
   alert and re-enables; confirming state disables actions.
5. Locale/RTL — Arabic keys/formatting used, no hardcoded English strings in
   components, no physical left/right CSS.
