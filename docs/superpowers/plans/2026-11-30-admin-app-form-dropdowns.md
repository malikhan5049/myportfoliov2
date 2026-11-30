# Admin App Form Dropdowns Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the free-text Classification and Developer inputs on the gateway admin add-service form with data-backed selects, and add dimmed example placeholders to Menu links and Tags.

**Architecture:** Pure helpers derive classification options from already-loaded AppCards and format user labels; the form renders native selects through `ValidatedField inputTag="select"`, with an “Add new…” sentinel that swaps the classification select for a text input while preserving required validation. All new copy lives in `landing.json`; no backend or schema change.

**Tech Stack:** React 18, TypeScript, react-hook-form, react-bootstrap, react-jhipster `ValidatedForm`/`ValidatedField`, Redux Toolkit, Vitest, Cypress.

**Spec:** `docs/superpowers/specs/2026-11-30-admin-app-form-dropdowns-design.md`

## Global Constraints

- No new npm dependencies; no react-select, Headless UI, or Radix.
- Every new UI string gets a key under `landing.admin.fields` in `gateway/src/main/webapp/i18n/en/landing.json`.
- Do not modify `reactive-mf.jdl`, regenerate entities, or change the `AppCard` model / Liquibase changelogs.
- Do not change the generated `app-card-update.tsx` form.
- Keep all existing `data-cy` ids; the revealed custom-classification input adds `adminAppClassificationCustom`.
- This worktree already has unrelated user modifications: stage only the files named in each task.
- Frontend unit tests are Vitest; e2e tests are Cypress. Run npm from the repo root for workspace scripts.

## Review Focus

- No cards loaded yet → classification select still offers “Add new…” and required validation holds. Task 1 unit test `returns an empty list when no cards are loaded`; Task 2 i18n/form wiring; Task 3 cypress checks the sentinel option is present.
- Duplicate or whitespace-only classifications → deduped, trimmed, sorted. Task 1 unit test `returns a sorted, deduped list of trimmed non-empty values`.
- Switching to “Add new…” after choosing an existing value must not leave a stale value that satisfies validation. Task 3 cypress test `clears the previous classification when Add new is chosen`.
- `GET /api/users` rejected or empty → developer select still renders with only the “None” option and the form stays usable. Task 1 unit test `uses the login when no name is present`; Task 2 uses `users ?? []`; Task 3 cypress asserts the select is visible with the None option.
- Menu-links example must itself be valid JSON under the existing `isMenuLinksJson` validator, and placeholders must not become submitted values. Task 2 unit test `menu links placeholder is valid JSON`; Task 3 cypress asserts `placeholder` attributes.

---

### Task 1: Form option helpers

**Files:**

- Create: `gateway/src/main/webapp/app/modules/landing/admin-app-form.utils.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/admin-app-form.utils.spec.ts`

**Interfaces:**

- Consumes: `IAppCard` from `app/shared/model/app-card.model`; `IUser` from `app/shared/model/user.model`.
- Produces:
  - `ADD_NEW_CLASSIFICATION: string` — literal `'__add_new__'`.
  - `collectClassifications(cards: readonly Pick<IAppCard, 'classification'>[]): string[]` — trimmed, non-empty, deduped, sorted with `localeCompare`.
  - `userDisplayName(user: Pick<IUser, 'login' | 'firstName' | 'lastName'>): string` — `${firstName} ${lastName}`.trim() when either name exists, otherwise `login`.

- [ ] **Step 1: Write the failing tests**

Create `admin-app-form.utils.spec.ts` with these cases (cast fixtures to `Parameters<typeof collectClassifications>[0]` where needed):

```ts
describe('collectClassifications', () => {
  it('returns a sorted, deduped list of trimmed non-empty values', () => {
    expect(
      collectClassifications([
        { classification: ' Data ' },
        { classification: 'Platform' },
        { classification: 'Data' },
        { classification: '  ' },
        { classification: undefined },
      ] as Parameters<typeof collectClassifications>[0]),
    ).toEqual(['Data', 'Platform']);
  });

  it('returns an empty list when no cards are loaded', () => {
    expect(collectClassifications([])).toEqual([]);
  });
});

describe('userDisplayName', () => {
  it('uses the login when no name is present', () => {
    expect(userDisplayName({ login: 'admin', firstName: undefined, lastName: undefined })).toBe('admin');
  });

  it('prefers the full name when present', () => {
    expect(userDisplayName({ login: 'jdoe', firstName: 'Jane', lastName: 'Doe' })).toBe('Jane Doe');
  });

  it('exposes the add-new sentinel', () => {
    expect(ADD_NEW_CLASSIFICATION).toBe('__add_new__');
  });
});
```

- [ ] **Step 2: Run the tests to verify they fail**

Run in `gateway/`: `npx vitest run src/main/webapp/app/modules/landing/admin-app-form.utils.spec.ts`
Expected: FAIL because `admin-app-form.utils.ts` does not exist.

- [ ] **Step 3: Implement the helpers**

Create `admin-app-form.utils.ts` exporting exactly the three signatures above. Use a `Set` for dedupe (matching `trimAll` in `settings-drawer.tsx:22-33`) and `.sort((a, b) => a.localeCompare(b))`. Ignore nullish/non-string classifications.

- [ ] **Step 4: Run the tests to verify they pass**

Run in `gateway/`: `npx vitest run src/main/webapp/app/modules/landing/admin-app-form.utils.spec.ts`
Expected: PASS, 5 tests.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/admin-app-form.utils.ts gateway/src/main/webapp/app/modules/landing/admin-app-form.utils.spec.ts
git commit -m "test: add admin form option helpers"
```

---

### Task 2: Wire the form and i18n copy

**Files:**

- Modify: `gateway/src/main/webapp/i18n/en/landing.json:22-36`
- Modify: `gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx:1-10,99-110,180-223`
- Test: `gateway/src/main/webapp/app/modules/landing/admin-app-form.i18n.spec.ts`

**Interfaces:**

- Consumes: all three exports from Task 1; `getUsers` from `app/shared/reducers/user-management`; `useFormContext` from `react-hook-form`.
- Produces: `ClassificationField` (local component in `admin-app-form.tsx`) rendered as a direct child of `ValidatedForm`; no new exported APIs.

- [ ] **Step 1: Write the failing i18n test**

Create `admin-app-form.i18n.spec.ts` importing `landing` from `../../../i18n/en/landing.json` and asserting:

```ts
const fields = landing.landing.admin.fields;

it('has all new field copy keys', () => {
  expect(fields.classificationSelect).toBeTruthy();
  expect(fields.classificationAddNew).toBeTruthy();
  expect(fields.developerNone).toBeTruthy();
  expect(fields.menuLinksPlaceholder).toBeTruthy();
  expect(fields.tagsPlaceholder).toBeTruthy();
});

it('menu links placeholder is valid JSON', () => {
  const parsed = JSON.parse(fields.menuLinksPlaceholder);
  expect(typeof parsed).toBe('object');
  expect(parsed).not.toBeNull();
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run in `gateway/`: `npx vitest run src/main/webapp/app/modules/landing/admin-app-form.i18n.spec.ts`
Expected: FAIL because the keys are missing.

- [ ] **Step 3: Add the i18n keys**

Add to `landing.admin.fields` in `gateway/src/main/webapp/i18n/en/landing.json`:

- `classificationSelect`: `"Select classification"`
- `classificationAddNew`: `"Add new…"`
- `developerNone`: `"None"`
- `menuLinksPlaceholder`: `"[{\"label\":\"Docs\",\"url\":\"https://example.com/docs\"}]"`
- `tagsPlaceholder`: `"catalog, gateway, onboarding"`

Do not change any existing key.

- [ ] **Step 4: Verify the i18n test passes**

Run in `gateway/`: `npx vitest run src/main/webapp/app/modules/landing/admin-app-form.i18n.spec.ts`
Expected: PASS, 2 tests.

- [ ] **Step 5: Add the form data sources**

In `admin-app-form.tsx`, add `useEffect` to the React import, import `getUsers` from `app/shared/reducers/user-management`, and import `ADD_NEW_CLASSIFICATION`, `collectClassifications`, `userDisplayName` from `./admin-app-form.utils`. Inside `AdminAppForm`, **before** the `if (!isAdmin) return null;` guard, add:

- `const cards = useAppSelector(state => state.gateway.appCard.entities ?? []);`
- `const users = useAppSelector(state => state.userManagement.users ?? []);`
- `const classifications = collectClassifications(cards);`
- `useEffect(() => { if (account?.authorities?.includes(Authority.ADMIN)) void dispatch(getUsers({})); }, [dispatch, account]);`

Keep `defaultValues`, `saveEntity`, all existing validators, and the submit mapping unchanged.

- [ ] **Step 6: Add the classification select component**

Define `ClassificationField` in `admin-app-form.tsx` above `AdminAppForm`, taking `{ options }: { options: string[] }`. It must:

- Use `const { setValue } = useFormContext();` and local `const [adding, setAdding] = useState(false);`.
- Render a `ValidatedField` with `inputTag="select"`, `name="classification"`, `id="landing-admin-classification"`, `data-cy="adminAppClassification"`, `validate={{ required: requiredRule() }}`, and option children: empty value labelled `landing.admin.fields.classificationSelect`, one option per `options` value, and a final option with `value={ADD_NEW_CLASSIFICATION}` labelled `landing.admin.fields.classificationAddNew`.
- On select change: when the value is `ADD_NEW_CLASSIFICATION`, call `setValue('classification', '', { shouldValidate: true })` and `setAdding(true)`; otherwise `setValue('classification', value, { shouldValidate: true })` and `setAdding(false)`.
- When `adding` is true, render instead a text `ValidatedField` with the same `name="classification"`, `id="landing-admin-classification"`, `data-cy="adminAppClassificationCustom"`, `validate={{ required: requiredRule() }}`, and label `landing.admin.fields.classification`.

Render `<ClassificationField options={classifications} />` as a direct child of `ValidatedForm` in place of the current classification field (lines 180-187), so react-hook-form registers it.

- [ ] **Step 7: Replace the developer field and add placeholders**

In the same `ValidatedForm`:

- Replace the developer input (lines 217-223) with a `ValidatedField` using `inputTag="select"`, `name="developerName"`, `id="landing-admin-developer-name"`, `data-cy="adminAppDeveloperName"`, no validator, and option children: empty value labelled `landing.admin.fields.developerNone`, then one option per user with `value={user.login}` and label `userDisplayName(user)`.
- Add `placeholder={translate('landing.admin.fields.menuLinksPlaceholder')}` to the menu-links field (lines 200-209).
- Add `placeholder={translate('landing.admin.fields.tagsPlaceholder')}` to the tags field (lines 210-216).

- [ ] **Step 8: Verify build and unit tests**

Run from the repo root:

- `npm run webapp:test --workspace gateway`
- `npm run lint --workspace gateway`

Expected: both PASS; no TypeScript or lint errors in the changed files.

- [ ] **Step 9: Commit**

```bash
git add gateway/src/main/webapp/i18n/en/landing.json gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx gateway/src/main/webapp/app/modules/landing/admin-app-form.i18n.spec.ts
git commit -m "feat: add data-backed selects and hints to admin app form"
```

---

### Task 3: Update Cypress coverage

**Files:**

- Modify: `gateway/src/test/javascript/cypress/e2e/catalog/catalog.cy.ts:69-82`

**Interfaces:**

- Consumes: `data-cy` ids from Task 2 — `adminAppClassification`, `adminAppClassificationCustom`, `adminAppDeveloperName`, `adminAppMenuLinks`, `adminAppTags`.
- Produces: no new APIs.

- [ ] **Step 1: Write the failing e2e assertions**

In the existing test, after `cy.get('[data-cy="adminAppTitle"]').should('be.visible');` (line 71), add assertions that:

- `adminAppMenuLinks` has a `placeholder` containing `[{` and `example.com`.
- `adminAppTags` has a `placeholder` containing `catalog`.
- `adminAppDeveloperName` is visible and has an option with empty value.
- `adminAppClassification` has an option whose text equals the translated “Add new…” label (`Add new…`).

Replace lines 78-79 with: select `Add new…` from `adminAppClassification`, then type `externalClassification` into `adminAppClassificationCustom`.

Add a separate `it` case that selects an existing classification (`Platform`, seeded per the comment at line 64), then switches to `Add new…`, asserts `adminAppClassificationCustom` is empty, submits, and asserts the required error is shown.

- [ ] **Step 2: Run the e2e suite**

From the repo root: `npm run ci:e2e:prepare`, then `npm run ci:e2e:run`, then `npm run ci:e2e:teardown` (Docker must be running per repo prerequisites).
Expected: the updated catalog spec passes, including creation with the custom classification and the required-error case. The RED phase for this behavior is covered by Task 1 and Task 2 unit tests, which were written before implementation.

- [ ] **Step 3: Commit**

```bash
git add gateway/src/test/javascript/cypress/e2e/catalog/catalog.cy.ts
git commit -m "test: cover admin form selects and placeholders"
```
