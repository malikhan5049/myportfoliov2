# mfg `/plan` Page UX Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn the unstyled mfg `/plan` page into a responsive, readable card-based plan view with formatted money/dates, translated labels and badges, and clear commitment confirmation controls, without changing backend contracts.

**Architecture:** Pure formatting/label helpers in `plan-format.ts`; presentational `PlanItemRow` and `CommitmentCard` components; `PlanPage` composes header, states, ledger summary/events and commitments; a new `plan.scss` (imported from the remote entry) supplies the visual design using existing CSS tokens with Bootstrap fallbacks. i18n keys are added symmetrically to `en` and `ar-ly` `mfgPlan.json`.

**Tech Stack:** React, Redux Toolkit, `react-jhipster` `translate`/`Translate`, `dayjs`, Bootstrap 5.3 / react-bootstrap, SCSS, Vitest + Testing Library.

**Spec:** `docs/superpowers/specs/2026-12-26-mfg-plan-page-ux-design.md`

## Global Constraints

- Scope is `mfg` frontend only; do not modify Java/backend, gateway, calendar, browse, home, header or footer files.
- The worktree is shared with unrelated uncommitted changes (`mfg/src/main/webapp/app/modules/home/home.scss`, `header.scss`, `header-styles.spec.ts`, gateway/calendar in-flight edits). Never run `git add -A` or `git add .`; stage only the files named in each task.
- Every new UI string uses a key in both `mfg/src/main/webapp/i18n/en/mfgPlan.json` and `ar-ly/mfgPlan.json`; never hardcode visible English text in JSX. Arabic values must be real translations, and key sets must be identical.
- Keep existing `data-cy` / `data-testid` attributes and Redux/API behaviour: `plan-page`, `plan-loading`, `plan-error`, `plan-retry`, `plan-sign-in`, `ledger`, `ledger-total`, `ledger-empty`, `ledger-events` (`li`), `ledger-event-{id}`, `ledger-credits`, `commitments`, `commitments-empty`, `commitment-{id}`, `plan-item-{id}` with `data-outcome`, `confirm-amount-{id}`, `confirm-used-{id}`, `confirm-not-used-{id}`, `confirm-lapsed-{id}`.
- Within 576px viewports layout collapses cleanly; use logical CSS properties for RTL.
- Targeted verification command from repo root:
  `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan`
- Format changed files before committing: `npx prettier --write <changed files>`.

## Review Focus

1. Null/absent optional fields (title, city, budget, startsAt, deadline, plannedAmount, empty events/commitments) — no `null`, `NaN`, `Invalid Date`, blank gaps.
2. Unknown enum values (`kind`, `status`, `grade`) from future backend data — fall back to raw label; page still renders.
3. Long titles/cities and large amounts on narrow screens and RTL — wrapping, no horizontal overflow, controls stack.
4. Confirm edge cases — non-positive amount keeps Used disabled; failure shows the error alert and re-enables controls; confirming disables item actions.
5. Locale/RTL — `ar-ly` formatting and keys used; no hardcoded strings in JSX; no physical left/right CSS.

---

### Task 1: Formatting and label helpers

**Files:**

- Create: `mfg/src/main/webapp/app/modules/plan/plan-format.ts`
- Test: `mfg/src/main/webapp/app/modules/plan/plan-format.spec.ts`

**Interfaces:**

- Consumes: `CommitmentOutcome` from `./api/plan-api`; `dayjs` and `app/config/dayjs` side-effect import; existing `i18n/{en,ar-ly}/mfgPlan.json`.
- Produces (exact exports):
  - `formatAmount(amount: number | string | null | undefined, locale?: string): string`
  - `formatDateTime(value: string | null | undefined, locale?: string): string`
  - `commitmentKindKey(kind: string): string | undefined`
  - `commitmentStatusKey(status: string): string | undefined`
  - `savingsGradeKey(grade: string): string | undefined`
  - `outcomeLabelKey(outcome: CommitmentOutcome): string`

- [ ] **Step 1: Write failing tests** in `plan-format.spec.ts`:

```ts
import { describe, expect, it } from 'vitest';
import arPlan from '../../../../i18n/ar-ly/mfgPlan.json';
import enPlan from '../../../../i18n/en/mfgPlan.json';
import { commitmentKindKey, commitmentStatusKey, formatAmount, formatDateTime, outcomeLabelKey, savingsGradeKey } from './plan-format';

const lookup = (bundle: unknown, key: string): unknown =>
  key
    .split('.')
    .reduce<unknown>((node, part) => (node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined), bundle);

describe('plan formatting', () => {
  it('formats SAR amounts for the active locale', () => {
    expect(formatAmount(245.5, 'en')).toBe(
      new Intl.NumberFormat('en', { style: 'currency', currency: 'SAR', minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(245.5),
    );
    expect(formatAmount('245.5', 'en')).toBe(formatAmount(245.5, 'en'));
    expect(formatAmount(null, 'en')).toBe(formatAmount(0, 'en'));
    expect(formatAmount(245.5, 'ar-ly')).not.toBe(formatAmount(245.5, 'en'));
    expect(formatAmount(245.5, 'ar-ly')).toContain('ر.س');
  });

  it('formats dates in the active locale and handles empty/invalid input', () => {
    expect(formatDateTime('2026-11-01T10:00:00', 'en')).toBe('1 Nov 2026, 10:00');
    expect(formatDateTime('2026-11-01T10:00:00', 'ar-ly')).toContain('نوفمبر');
    expect(formatDateTime(null, 'en')).toBe('');
    expect(formatDateTime('', 'en')).toBe('');
    expect(formatDateTime('not-a-date', 'en')).toBe('');
  });

  it('maps known enum values to i18n keys and leaves unknowns unmapped', () => {
    expect(commitmentKindKey('PLAN')).toBe('mfgPlan.commitment.kind.PLAN');
    expect(commitmentKindKey('OCCASION')).toBe('mfgPlan.commitment.kind.OCCASION');
    expect(commitmentKindKey('WATCH')).toBe('mfgPlan.commitment.kind.WATCH');
    expect(commitmentKindKey('OTHER')).toBeUndefined();
    expect(commitmentStatusKey('ACTIVE')).toBe('mfgPlan.commitment.status.ACTIVE');
    expect(commitmentStatusKey('OPEN')).toBe('mfgPlan.commitment.status.OPEN');
    expect(commitmentStatusKey('DRAFT')).toBe('mfgPlan.commitment.status.DRAFT');
    expect(commitmentStatusKey('PAUSED')).toBeUndefined();
    expect(savingsGradeKey('VERIFIED')).toBe('mfgPlan.ledger.grade.VERIFIED');
    expect(savingsGradeKey('SELF_REPORTED')).toBe('mfgPlan.ledger.grade.SELF_REPORTED');
    expect(savingsGradeKey('OTHER')).toBeUndefined();
    expect(outcomeLabelKey('USED')).toBe('mfgPlan.item.confirmedUsed');
    expect(outcomeLabelKey('NOT_USED')).toBe('mfgPlan.item.confirmedNotUsed');
    expect(outcomeLabelKey('LAPSED')).toBe('mfgPlan.item.confirmedLapsed');
  });

  it('resolves every mapped label key in both locale bundles', () => {
    const keys = [
      ...['PLAN', 'OCCASION', 'WATCH'].map(commitmentKindKey),
      ...['ACTIVE', 'OPEN', 'DRAFT'].map(commitmentStatusKey),
      ...['VERIFIED', 'SELF_REPORTED'].map(savingsGradeKey),
      ...(['USED', 'NOT_USED', 'LAPSED'] as const).map(outcomeLabelKey),
    ];
    for (const key of keys) {
      expect(key, 'missing mapping').toBeTruthy();
      expect(typeof lookup(enPlan, key!), `en ${key}`).toBe('string');
      expect(typeof lookup(arPlan, key!), `ar-ly ${key}`).toBe('string');
    }
  });
});
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan/plan-format.spec.ts`
Expected: FAIL — module `./plan-format` not found.

- [ ] **Step 3: Implement `plan-format.ts`**

```ts
import dayjs from 'dayjs';
import 'app/config/dayjs';
import type { CommitmentOutcome } from './api/plan-api';

const CURRENCY = 'SAR';
const DATE_TIME_FORMAT = 'D MMM YYYY, HH:mm';

export const formatAmount = (amount: number | string | null | undefined, locale = 'en'): string =>
  new Intl.NumberFormat(locale || 'en', {
    style: 'currency',
    currency: CURRENCY,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number(amount ?? 0));

export const formatDateTime = (value: string | null | undefined, locale = 'en'): string => {
  if (!value) return '';
  const date = dayjs(value);
  if (!date.isValid()) return '';
  return date.locale(locale || 'en').format(DATE_TIME_FORMAT);
};

const KIND_KEYS: Record<string, string> = {
  PLAN: 'mfgPlan.commitment.kind.PLAN',
  OCCASION: 'mfgPlan.commitment.kind.OCCASION',
  WATCH: 'mfgPlan.commitment.kind.WATCH',
};

const STATUS_KEYS: Record<string, string> = {
  ACTIVE: 'mfgPlan.commitment.status.ACTIVE',
  OPEN: 'mfgPlan.commitment.status.OPEN',
  DRAFT: 'mfgPlan.commitment.status.DRAFT',
};

const GRADE_KEYS: Record<string, string> = {
  VERIFIED: 'mfgPlan.ledger.grade.VERIFIED',
  SELF_REPORTED: 'mfgPlan.ledger.grade.SELF_REPORTED',
};

const OUTCOME_KEYS: Record<CommitmentOutcome, string> = {
  USED: 'mfgPlan.item.confirmedUsed',
  NOT_USED: 'mfgPlan.item.confirmedNotUsed',
  LAPSED: 'mfgPlan.item.confirmedLapsed',
};

export const commitmentKindKey = (kind: string): string | undefined => KIND_KEYS[kind];
export const commitmentStatusKey = (status: string): string | undefined => STATUS_KEYS[status];
export const savingsGradeKey = (grade: string): string | undefined => GRADE_KEYS[grade];
export const outcomeLabelKey = (outcome: CommitmentOutcome): string => OUTCOME_KEYS[outcome];
```

Note: `formatDateTime` tests for invalid input rely on dayjs returning an invalid date; if `dayjs('not-a-date').isValid()` returns true in the installed version, tighten with a strict format check (`customParseFormat` is already loaded) so `'not-a-date'` yields `''`.

- [ ] **Step 4: Run tests to verify they pass** (the key-existence test will still fail until Task 2 adds the i18n keys; that is expected — confirm the formatting and mapping assertions pass, then proceed).

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan/plan-format.spec.ts`

- [ ] **Step 5: Commit only the new helpers**

```bash
git add mfg/src/main/webapp/app/modules/plan/plan-format.ts mfg/src/main/webapp/app/modules/plan/plan-format.spec.ts
git commit -m "feat(mfg): add plan formatting and label helpers"
```

---

### Task 2: Add i18n keys for the plan page

**Files:**

- Modify: `mfg/src/main/webapp/i18n/en/mfgPlan.json`
- Modify: `mfg/src/main/webapp/i18n/ar-ly/mfgPlan.json`

**Interfaces:**

- Consumes: Task 1 key names.
- Produces: both bundles with identical key sets including every key in the spec table.

- [ ] **Step 1: Add the new keys to both JSON files** exactly as listed in the design doc table:

`en`: `subtitle`, `ledger.grade.{VERIFIED,SELF_REPORTED}`, `commitments.{subtitle,budget,deadline,startsAt,noItems}`, `commitment.kind.{PLAN,OCCASION,WATCH}`, `commitment.status.{ACTIVE,OPEN,DRAFT}`, `item.plannedAmount`; update `item.amountLabel` to `Amount spent`.
`ar-ly`: matching keys with the Arabic strings from the table; update `item.amountLabel` to `المبلغ المستخدم`. Keep existing keys and placeholders unchanged (`ledger.total` must still contain `{{amount}}`, `mapCredits`/`routeCredits` must still contain `{{credits}}`).

- [ ] **Step 2: Run the plan tests**

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan`
Expected: PASS — including `plan-core.spec.ts` i18n bundle parity and `plan-format.spec.ts` key-resolution test.

- [ ] **Step 3: Commit only the two bundles**

```bash
git add mfg/src/main/webapp/i18n/en/mfgPlan.json mfg/src/main/webapp/i18n/ar-ly/mfgPlan.json
git commit -m "feat(mfg): add plan page i18n copy"
```

---

### Task 3: Commitment components and PlanPage composition

**Files:**

- Modify: `mfg/src/main/webapp/app/modules/plan/api/plan-api.ts` (add `title?: string | null;` to `CommitmentView`)
- Create: `mfg/src/main/webapp/app/modules/plan/components/PlanItemRow.tsx`
- Create: `mfg/src/main/webapp/app/modules/plan/components/CommitmentCard.tsx`
- Modify: `mfg/src/main/webapp/app/modules/plan/components/PlanPage.tsx`
- Modify: `mfg/src/main/webapp/app/modules/plan/components/PlanPage.spec.tsx`

**Interfaces:**

- Consumes (Task 1): `formatAmount`, `formatDateTime`, `commitmentKindKey`, `commitmentStatusKey`, `savingsGradeKey`, `outcomeLabelKey`. Redux: `confirmItem`, `loadPlanData`, `selectPlan`, `PlanState`; API types `CommitmentItemView`, `CommitmentView`, `CommitmentOutcome`.
- Produces:
  - `PlanItemRow({ item, authenticated, confirming, locale }: { item: CommitmentItemView; authenticated: boolean; confirming: boolean; locale: string })` — named export from `components/PlanItemRow.tsx`.
  - `CommitmentCard({ commitment, authenticated, confirmingId, locale }: { commitment: CommitmentView; authenticated: boolean; confirmingId: number | null; locale: string })` — named export from `components/CommitmentCard.tsx`.
  - `PlanPage` named/default export unchanged signature.

- [ ] **Step 1: Add new tests to `PlanPage.spec.tsx` and update the two amount expectations**

Update `translate('mfgPlan.ledger.total', { amount: '245.50' })` → `translate('mfgPlan.ledger.total', { amount: formatAmount(245.5, 'en') })` and `{ amount: '320.50' }` → `{ amount: formatAmount(320.5, 'en') }` (import `formatAmount`, `formatDateTime` from `../plan-format`).

Add tests:

```tsx
it('shows translated labels, formatted metadata and no raw machine values', async () => {
  // mocks return commitments: [{ id: 9, kind: 'PLAN', title: 'Winter dining plan', status: 'ACTIVE',
  //   city: 'Riyadh', budgetAmount: 500, startsAt: '2026-12-01T08:00:00Z', deadline: '2026-12-31T20:00:00Z',
  //   items: [{ id: 21, offerId: 7, plannedAmount: 75, outcome: null, resolvedAt: null }] }]
  // and the existing initialLedger.
  renderPlanPage(true);
  await waitFor(() => expect(byCy('commitment-9')).toBeTruthy());
  expect(screen.getByText('Winter dining plan')).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.commitment.kind.PLAN'))).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.commitment.status.ACTIVE'))).toBeTruthy();
  expect(screen.getByText('Riyadh')).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.commitments.budget', { amount: formatAmount(500, 'en') }))).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.commitments.startsAt', { date: formatDateTime('2026-12-01T08:00:00Z', 'en') }))).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.commitments.deadline', { date: formatDateTime('2026-12-31T20:00:00Z', 'en') }))).toBeTruthy();
  expect(screen.getByText(translate('mfgPlan.ledger.grade.SELF_REPORTED'))).toBeTruthy();
  expect(screen.queryByText('SELF_REPORTED')).toBeNull();
  expect(screen.queryByText('ACTIVE')).toBeNull();
  expect(byCy('ledger').textContent).not.toContain('2026-11-01T10:00:00Z');
  expect(byCy('commitment-9').textContent).not.toContain('2026-12-31T20:00:00Z');
});

it('labels the amount input and shows the planned amount hint', async () => {
  // existing authenticated openCommitments fixture
  renderPlanPage(true);
  await waitFor(() => expect(byCy('confirm-amount-21')).toBeTruthy());
  expect(screen.getByLabelText(translate('mfgPlan.item.amountLabel'))).toBe(byCy('confirm-amount-21'));
  expect(screen.getByText(translate('mfgPlan.item.plannedAmount', { amount: formatAmount(75, 'en') }))).toBeTruthy();
});

it('falls back to raw labels for unknown kind/status and omits null metadata', async () => {
  // mocks return commitments: [{ id: 10, kind: 'CUSTOM', title: null, status: 'PAUSED', city: null,
  //   budgetAmount: null, startsAt: null, deadline: null, items: [] }]
  renderPlanPage(true);
  await waitFor(() => expect(byCy('commitment-10')).toBeTruthy());
  expect(screen.getByText('CUSTOM')).toBeTruthy();
  expect(screen.getByText('PAUSED')).toBeTruthy();
  expect(byCy('commitment-10').textContent).not.toContain('null');
  expect(screen.getByText(translate('mfgPlan.commitments.noItems'))).toBeTruthy();
});
```

- [ ] **Step 2: Run tests to verify new assertions fail**

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan/components/PlanPage.spec.tsx`
Expected: FAIL on the new label/format assertions (raw `PLAN`/`OPEN`/`SELF_REPORTED`/ISO text still rendered).

- [ ] **Step 3: Implement `PlanItemRow.tsx`**

Exact behaviour and selectors:

- `li.plan-item` with `data-cy={`plan-item-${item.id}`}` and `data-outcome={item.outcome ?? undefined}`.
- `.plan-item__summary` contains the planned-amount hint when `item.plannedAmount != null`:
  `translate('mfgPlan.item.plannedAmount', { amount: formatAmount(item.plannedAmount, locale) })`.
- When `item.outcome` is set: render `.plan-item__summary` only, with outcome badge
  `span.plan-badge.plan-badge--{success|neutral|danger}` and text `translate(outcomeLabelKey(item.outcome))` (USED → success, NOT_USED → neutral, LAPSED → danger).
- When unresolved and `!authenticated`: append `span.plan-item__hint` with `translate('mfgPlan.item.unavailable')`.
- When unresolved and authenticated: append `.plan-item__actions` containing:
  - `.plan-item__field` with `<label className="form-label plan-item__label" htmlFor={`confirm-amount-input-${item.id}`}>` text `translate('mfgPlan.item.amountLabel')` and `<input id=... className="form-control form-control-sm plan-item__input" data-cy={`confirm-amount-${item.id}`} type="number" min="0" step="0.01" value={amount} onChange=... />`.
  - `.plan-item__buttons` with the existing three buttons, now classed `btn btn-sm btn-primary` (used, `data-cy=confirm-used-${id}`), `btn btn-sm btn-outline-secondary` (not used, `data-cy=confirm-not-used-${id}`), `btn btn-sm btn-outline-danger` (lapsed, `data-cy=confirm-lapsed-${id}`). Keep the existing `canConfirmUsed` rule (`amount.trim() !== '' && Number.isFinite(parsed) && parsed > 0`), `disabled={!canConfirmUsed || confirming}` for used, `disabled={confirming}` for the other two, `aria-busy={confirming || undefined}` on the action group, and the same `dispatch(confirmItem(...))` payloads.

- [ ] **Step 4: Implement `CommitmentCard.tsx`**

- `article.plan-commitment[data-cy=commitment-${commitment.id}]`.
- Header `.plan-commitment__header`: `h3.plan-commitment__title` shows `commitment.title?.trim()` when present, else translated kind label (`commitmentKindKey ? translate(key) : raw kind`). Badges `.plan-commitment__badges`: status badge when `commitmentStatusKey` exists (fallback raw when missing? Always render a badge with `statusKey ? translate(statusKey) : commitment.status` using `.plan-badge--primary` for ACTIVE/OPEN and `.plan-badge--neutral` for DRAFT/unknown); kind badge `.plan-badge--neutral` only when a title was shown.
- Meta `.plan-commitment__meta` renders chips `.plan-chip` only for non-null fields: city text, `translate('mfgPlan.commitments.budget', { amount: formatAmount(commitment.budgetAmount, locale) })`, `translate('mfgPlan.commitments.startsAt', { date: formatDateTime(commitment.startsAt, locale) })`, `translate('mfgPlan.commitments.deadline', { date: formatDateTime(commitment.deadline, locale) })`. Omit the meta container when no fields are present.
- Items: if empty render `p.plan-empty.plan-empty--compact` with `translate('mfgPlan.commitments.noItems')`; else `ul.plan-commitment__items` mapping `PlanItemRow` with `confirming={confirmingId === item.id}` and `locale`.

- [ ] **Step 5: Rewrite `PlanPage.tsx` composition**

- Import `useAppSelector`, `useAppDispatch` from `app/config/store`, `useSelector` from `react-redux`.
- `plan = useSelector<{ plan: PlanState }, PlanState>(selectPlan)`; `isAuthenticated = Boolean(useAppSelector(state => state.authentication?.isAuthenticated))`; `locale = useSelector<{ locale?: { currentLocale?: string } }, string | undefined>(state => state.locale?.currentLocale) || 'en'`.
- Render structure per design:
  - `div.plan-page[data-testid=plan-page]` with `header.plan-page__header` (`h1.plan-page__title`, `p.plan-page__subtitle`).
  - Loading: `div.plan-page__state[data-cy=plan-loading][role=status]` with `span.spinner-border.spinner-border-sm[aria-hidden=true]` and `translate('mfgPlan.loading')`.
  - Error: `div.alert.alert-danger.plan-alert[role=alert][data-cy=plan-error]` with `translate('mfgPlan.error')` and `button.btn.btn-sm.btn-outline-danger[data-cy=plan-retry]` text `translate('mfgPlan.retry')`.
  - Sign-in: `div.plan-callout[data-cy=plan-sign-in]` with `p.plan-callout__text` containing `translate('mfgPlan.signInPrompt')`.
  - Ledger (`isAuthenticated && plan.ledger`): `section.plan-section[data-cy=ledger]` with `h2.plan-section__title` (`mfgPlan.ledger.title`) and `.plan-summary-grid` containing:
    - `.plan-stat.plan-stat--accent` with `p.plan-stat__value[data-cy=ledger-total]` text `translate('mfgPlan.ledger.total', { amount: formatAmount(ledger.totalSaved, locale) })`.
    - `.plan-stat` with `span.plan-stat__label` (`mfgPlan.ledger.credits`) and `ul.plan-credit-list[data-cy=ledger-credits]` whose two `li` contain exactly `translate('mfgPlan.ledger.mapCredits', { credits: ledger.credits.mapSessionCredits })` and `translate('mfgPlan.ledger.routeCredits', { credits: ledger.credits.routeSearchCredits })`.
    - `.plan-panel` with `h3.plan-panel__title` (`mfgPlan.ledger.events`), then empty `p.plan-empty[data-cy=ledger-empty]` when no events, else `ul.plan-events[data-cy=ledger-events]` of `li.plan-event[data-cy=ledger-event-${id}]` containing `span.plan-event__amount` (`formatAmount(event.amount, locale)`), `span.plan-badge.plan-badge--{success|neutral}` with `gradeKey ? translate(gradeKey) : event.grade`, and `time.plan-event__date[dateTime=event.occurredAt]` text `formatDateTime(event.occurredAt, locale)`.
  - Commitments (`section.plan-section[data-cy=commitments]` always rendered): `h2.plan-section__title` (`mfgPlan.commitments.title`), `p.plan-section__subtitle` (`mfgPlan.commitments.subtitle`), then `p.plan-empty[data-cy=commitments-empty]` or `div.plan-commitments` mapping `CommitmentCard`.

- [ ] **Step 6: Run plan tests and verify they pass**

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan`
Expected: PASS.

- [ ] **Step 7: Commit only the task files**

```bash
git add mfg/src/main/webapp/app/modules/plan/api/plan-api.ts \
  mfg/src/main/webapp/app/modules/plan/components/PlanItemRow.tsx \
  mfg/src/main/webapp/app/modules/plan/components/CommitmentCard.tsx \
  mfg/src/main/webapp/app/modules/plan/components/PlanPage.tsx \
  mfg/src/main/webapp/app/modules/plan/components/PlanPage.spec.tsx
git commit -m "feat(mfg): render polished plan ledger and commitment cards"
```

---

### Task 4: Plan stylesheet, remote wiring and style guard

**Files:**

- Create: `mfg/src/main/webapp/app/modules/plan/plan.scss`
- Create: `mfg/src/main/webapp/app/modules/plan/plan-styles.spec.ts`
- Modify: `mfg/src/main/webapp/app/modules/plan/plan.tsx`

**Interfaces:**

- Consumes: class names emitted by Task 3; design tokens from spec (`--app-*` with `--bs-*` fallbacks).
- Produces: imported `plan.scss` in the remote entry; outer wrapper `.plan-module`.

- [ ] **Step 1: Write failing style-wiring test** `plan-styles.spec.ts`:

```ts
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

const entry = readFileSync(join(import.meta.dirname, 'plan.tsx'), 'utf8');
const styles = readFileSync(join(import.meta.dirname, 'plan.scss'), 'utf8');

describe('plan stylesheet wiring', () => {
  it('imports the plan stylesheet from the module entry', () => {
    expect(entry).toContain("import './plan.scss';");
  });

  it.each([
    '.plan-page',
    '.plan-summary-grid',
    '.plan-stat',
    '.plan-panel',
    '.plan-events',
    '.plan-commitment',
    '.plan-item',
    '.plan-badge',
    '.plan-empty',
    '.plan-callout',
  ])('defines %s', selector => {
    expect(styles).toContain(selector);
  });

  it('clears the legacy fixed top navbar', () => {
    expect(styles).toContain('.jh-navbar.fixed-top');
  });

  it('includes responsive, hover and reduced-motion guards', () => {
    expect(styles).toContain('max-width: 576px');
    expect(styles).toContain('@media (hover: hover)');
    expect(styles).toContain('@media (prefers-reduced-motion: reduce)');
  });
});
```

- [ ] **Step 2: Run it to verify it fails**

Run: `npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan/plan-styles.spec.ts`
Expected: FAIL — `plan.scss` missing / import absent.

- [ ] **Step 3: Create `plan.scss`**

Implement the visual design in the spec with these selectors and rules:

- `.plan-page`: max-width 1100px, margin-inline auto, padding `1rem 0.25rem 3rem`, flex column gap `1.5rem`. Add `.app-container:has(.jh-navbar.fixed-top) .plan-page { padding-top: 4.75rem; }` for legacy top-navbar clearance.
- Header: `.plan-page__header` (flex column, gap .25rem), `.plan-page__title` (`clamp(1.75rem, 2.5vw, 2.25rem)`, weight 700, letter-spacing -.02em, margin 0, color `var(--bs-emphasis-color)`), `.plan-page__subtitle` (color `var(--bs-secondary-color)`, margin 0, max-width 60ch).
- Cards: `.plan-stat`, `.plan-panel`, `.plan-commitment` use surface `var(--app-surface, var(--bs-body-bg, #fff))` (raised for stat/panel: `var(--app-surface-raised, var(--bs-tertiary-bg, #f6f7f9))`), border `1px solid var(--app-outline, var(--bs-border-color, rgba(127,127,127,.25)))`, radius 1rem, padding `1rem 1.25rem`, subtle shadow `var(--app-card-shadow, none)`, min-width 0.
- `.plan-stat--accent`: gradient background `linear-gradient(135deg, rgba(139,92,246,.16), rgba(236,72,153,.10))`, border-color `rgba(139,92,246,.35)`; `.plan-stat__value` font-size `clamp(1.35rem, 2.2vw, 1.8rem)`, weight 700, `font-variant-numeric: tabular-nums`, margin 0.
- `.plan-summary-grid`: `display: grid; grid-template-columns: repeat(auto-fit, minmax(230px, 1fr)); gap: 1rem;`.
- `.plan-section`: flex column gap .75rem; `.plan-section__title` 1.25rem weight 650 margin 0; `.plan-section__subtitle` `.9rem` secondary margin 0; `.plan-panel__title` `1rem` weight 600 margin `0 0 .5rem`; `.plan-credit-list` list-style none, margin 0, padding 0, flex column gap .35rem.
- `.plan-events`: list-style none, margin 0, padding 0; `.plan-event`: grid `minmax(7rem, auto) auto 1fr`, align-items center, gap .75rem, padding .75rem 0, border-top 1px solid `var(--app-outline, var(--bs-border-color))`, first-child border-top 0; `.plan-event__amount` weight 600, tabular-nums; `.plan-event__date` `.875rem` secondary, justify-self end; at `max-width: 576px` switch to two columns and place date on its own row aligned start.
- `.plan-badge`: inline-flex, align-items center, radius 999px, padding `.3rem .65rem`, `.75rem`, weight 600, line-height 1, white-space nowrap, border 1px solid transparent; variants using Bootstrap theme-aware variables:
  - `--success`: `--bs-success-bg-subtle` / `--bs-success-text-emphasis` / `--bs-success-border-subtle`;
  - `--danger`: `--bs-danger-bg-subtle` / `--bs-danger-text-emphasis` / `--bs-danger-border-subtle`;
  - `--primary`: `--bs-primary-bg-subtle` / `--bs-primary-text-emphasis` / `--bs-primary-border-subtle`;
  - `--neutral`: `--bs-secondary-bg-subtle` / `--bs-secondary-text-emphasis` / `--bs-secondary-border-subtle`.
- `.plan-commitments`: grid gap 1rem; `.plan-commitment`: flex column gap .75rem; `.plan-commitment__header` flex wrap space-between gap .5rem; `.plan-commitment__title` `1.05rem` weight 650 margin 0; `.plan-commitment__badges` flex wrap gap .4rem; `.plan-commitment__meta` flex wrap gap .4rem margin 0; `.plan-chip` `.8rem` padding `.25rem .6rem`, radius 999px, background raised/secondary, border outline.
- `.plan-commitment__items`: list-style none, margin 0, padding 0, flex column; `.plan-item`: flex wrap, align-items center, justify-content space-between, gap .75rem, padding `.75rem .5rem`, margin-inline `-.5rem`, border-top 1px solid outline, first-child border-top 0, radius .75rem, transition background-color .15s ease; `.plan-item__summary` flex wrap align center gap .5rem; `.plan-item__planned`, `.plan-item__hint` `.875rem` secondary, planned tabular-nums; `.plan-item__actions` flex wrap align-items flex-end gap `.5rem .75rem`; `.plan-item__field` flex column gap .25rem, min-width 8.5rem; `.plan-item__label` margin 0, `.75rem`, weight 600, secondary, text-transform uppercase, letter-spacing .04em; `.plan-item__input` width 9rem, max-width 100%, text-align end, tabular-nums; `.plan-item__buttons` flex wrap gap .4rem.
- `.plan-empty`: margin 0, padding `1.25rem`, text-align center, color secondary, border `1px dashed var(--app-outline-strong, var(--bs-border-color))`, radius `.85rem`; `.plan-empty--compact` padding `.75rem`; `.plan-page__state` flex align-center gap .5rem secondary padding `.75rem 0`; `.plan-alert` flex wrap align-center space-between gap .75rem radius `.85rem` margin 0; `.plan-callout` flex gap .75rem padding `1rem 1.25rem`, radius 1rem, border `1px solid var(--bs-info-border-subtle)`, background `var(--bs-info-bg-subtle)`, color `var(--bs-info-text-emphasis)`; `.plan-callout__text` margin 0.
- Interaction/a11y: `.plan-page :focus-visible { outline: 2px solid #8b5cf6; outline-offset: 2px; }`; hover background `var(--app-surface-hover, var(--bs-secondary-bg))` for `.plan-item:hover` and `.plan-event:hover` only inside `@media (hover: hover)`; under `@media (prefers-reduced-motion: reduce)` set transition none on `.plan-item`.
- Use only logical properties for spacing/alignment (no `left`/`right` physical properties); keep mobile rules in `@media (max-width: 576px)`.

- [ ] **Step 4: Update `plan.tsx`**

Add `import './plan.scss';` (after the other local imports, before `registerTranslations`). Change the wrapper `<div className="plan-page" data-testid="plan-page">` to `<div className="plan-module" data-testid="plan-page">` (keep `data-testid`).

- [ ] **Step 5: Format all changed files and run targeted plan tests**

Run:
`npx prettier --write <all changed files from Tasks 1–4>`
`npm run vitest-run --workspace mfg -- src/main/webapp/app/modules/plan`
Expected: PASS (all plan specs, including `plan-styles.spec.ts`).

- [ ] **Step 6: Run changed-file formatting check and whitespace check**

Run: `npx prettier --check <all changed files>`
Run: `git diff --check`
Expected: no formatting/whitespace errors.

- [ ] **Step 7: Commit only the stylesheet, test and entry file**

```bash
git add mfg/src/main/webapp/app/modules/plan/plan.scss \
  mfg/src/main/webapp/app/modules/plan/plan-styles.spec.ts \
  mfg/src/main/webapp/app/modules/plan/plan.tsx
git commit -m "feat(mfg): style the plan page and wire its stylesheet"
```

---

## Final review checklist

- [ ] Every item in the design's acceptance criteria is covered by a task and test.
- [ ] `git status --short` shows only expected plan/UX and doc files from this work plus pre-existing unrelated work untouched.
- [ ] Targeted plan tests pass; no backend/API or unrelated page files changed.
- [ ] New i18n keys exist in both locales with identical key sets and genuine Arabic copy.
- [ ] No raw enum labels, ISO timestamps, or unformatted amounts remain in rendered plan UI.
- [ ] Existing `data-cy` selectors used by `plan.cy.ts` are unchanged.
