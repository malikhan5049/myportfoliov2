# App Card Cover Image Upload Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let an admin upload a cover image for any catalog app card (and pick one when adding a service), persist it server-side in `app_card.cover_image_url`, and give the seeded Blog and Store cards distinct default covers.

**Architecture:** Reuse the generated `AppCard` entity and its existing POST/PATCH endpoints. The browser converts the chosen file to a `data:<mime>;base64,<data>` string with the existing `toBase64()` helper; the backend widens `app_card.cover_image_url` to `CLOB`, raises the WebFlux codec limit, and enforces a `@Size` cap by adding `@Valid` to PATCH. The edit affordance is admin-only and its callback is threaded through the real render chain (`landing.tsx` → `WidgetBoard` → `widget-mode.tsx` → `AppCardGrid` → `AppCard`).

**Tech Stack:** Spring Boot WebFlux + Spring Data R2DBC, Liquibase, PostgreSQL (Testcontainers), React 18 + TypeScript + Redux Toolkit (generated `app-card.reducer`), Vitest + Testing Library, react-jhipster i18n, SCSS.

**Spec:** `docs/superpowers/specs/2026-11-30-app-card-cover-upload-design.md`

## Global Constraints

- Every UI string lives in `gateway/src/main/webapp/i18n/en/landing.json`; `en` is the only locale. No hardcoded strings in components.
- Uploads are PNG/JPEG/GIF/WebP only; `image/svg+xml` is rejected as an upload. The two seeded SVG defaults are static files and are unaffected.
- Client-side cap: `MAX_COVER_BYTES = 1024 * 1024` (binary 1 MB, ≈1.4 MB as base64).
- Backend cap: `@Size(max = 2_000_000)` on `AppCard.coverImageUrl`; codec limit `4MB`.
- No new upload endpoint, no multipart, no upload directory, no BLOB table, no image processing.
- Reads require authentication only (existing `/api/**` rule); POST/PUT/PATCH/DELETE stay `@PreAuthorize("hasAuthority('ROLE_ADMIN')")`.
- `developer_avatar_url` is untouched.
- Static assets are imported module-relative in the webapp (`import x from '/content/images/...'`); Vite serves them from the webapp root in dev and Gradle copies them into `static/` for production.
- Run npm only from the repo root: `npm run webapp:test --workspace gateway`, `npm run backend:unit:test --workspace gateway`, `npm run prettier:check`.
- Backend integration tests need Docker running (Testcontainers).
- Work in the existing feature worktree `gateway-service-catalog`; do not create another worktree and do not regenerate the app from the JDL.
- Do not `git add` the unrelated uncommitted docs already present in the worktree; stage only the files each task lists.
- Never suppress type errors (`as any`, `@ts-ignore`, `@ts-expect-error`).

## Review Focus

1. **File exactly at the cap vs one byte over.** A 1 MB file is accepted; 1 MB + 1 byte is rejected. Pinned in Task 1 (`cover-upload.spec.ts`, boundary assertions).
2. **Unrecognized or empty MIME type** (`image/bmp`, `''`, missing `type`). Must be rejected as "wrong type" instead of silently producing a `data:;base64,` URL. Pinned in Task 1 (`cover-upload.spec.ts`).
3. **Re-selecting the same file after a rejection.** A file input fires no `change` event when the same file is chosen twice unless its value is cleared. Pinned in Task 2 (`app-card.spec.tsx`, "same file twice calls `onCoverChange` twice").
4. **A PATCH body that does not satisfy every `@NotNull` field** — the moment `@Valid` joins PATCH, a two-key `{id, coverImageUrl}` body is rejected. The card-edit call must send the whole card. A body above the entity cap (~2.7 MB base64) must also be a 400, not a 500. Pinned in Task 3 (call-site review + comment) and Task 5 (`AppCardResourceIT` full-entity long body, over-long rejection).
5. **A card whose `coverImageUrl` is an empty string.** Must fall back to `DEFAULT_COVER_SRC` rather than render a broken image. Pinned in Task 2 (`app-card.spec.tsx`).

---

## File Structure

**Create**

| File | Responsibility |
| --- | --- |
| `gateway/src/main/webapp/app/modules/landing/cover-upload.ts` | Upload policy: cap, accepted MIME types, validation, file→data-URL conversion |
| `gateway/src/main/webapp/app/modules/landing/cover-upload.spec.ts` | Unit tests for the policy above |
| `gateway/src/main/webapp/content/images/landing-blog-cover.svg` | Default cover for the seeded Blog card |
| `gateway/src/main/webapp/content/images/landing-store-cover.svg` | Default cover for the seeded Store card |
| `gateway/src/main/resources/config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml` | Widens `app_card.cover_image_url` to `${clobType}`, with a clearing rollback |
| `gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml` | Sets the Blog/Store default cover URLs |
| `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardCoverChangelogIT.java` | Proves the column widening, the rollback, and the seed defaults |

**Modify**

| File | Change |
| --- | --- |
| `gateway/src/main/webapp/app/modules/landing/app-card.tsx` | `canEdit`/`onCoverChange` props, edit button, hidden file input, inline validation error |
| `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx` | New affordance tests |
| `gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx` | Forward `canEdit`/`onCoverChange` to `AppCard` |
| `gateway/src/main/webapp/app/modules/landing/widget-mode.tsx` | Forward `canEdit`/`onCoverChange` from `WidgetBoard` to `AppCardGrid` |
| `gateway/src/main/webapp/app/modules/landing/widget-mode.spec.tsx` | Widget-path callback test |
| `gateway/src/main/webapp/app/modules/landing/landing.tsx` | `handleCoverChange` + failure alert, pass `canEdit={isAdmin}` |
| `gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx` | Optional cover file field, include `coverImageUrl` in the POST body |
| `gateway/src/main/webapp/app/modules/landing/admin-app-form.spec.tsx` | POST-body assertions |
| `gateway/src/main/webapp/app/modules/landing/app-card.scss` | `.app-card-cover-edit` and `.app-card-cover-error` styles |
| `gateway/src/main/webapp/i18n/en/landing.json` | `landing.card.*` and `landing.admin.*` keys |
| `gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java` | `@Size(max = 2_000_000)` on `coverImageUrl` |
| `gateway/src/main/java/com/okta/developer/gateway/web/rest/AppCardResource.java` | `@Valid` on the PATCH body parameter |
| `gateway/src/main/resources/config/application.yml` | `spring.codec.max-in-memory-size: 4MB` |
| `gateway/src/main/resources/config/liquibase/master.xml` | Register both new changelogs |
| `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardResourceIT.java` | Long-data-URL persist test, over-long rejection |
| `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardSeedIT.java` | Assert the two default cover URLs |

---

### Task 1: Cover upload policy helper

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/cover-upload.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/cover-upload.spec.ts`

**Interfaces:**
- Consumes: `toBase64(file: File, callback: (base64Data: string) => void): void` from `app/shared/jhipster/data-utils`.
- Produces:
  - `MAX_COVER_BYTES: number` (= `1048576`)
  - `ACCEPTED_COVER_TYPES: string[]` (= `['image/png', 'image/jpeg', 'image/gif', 'image/webp']`)
  - `COVER_ACCEPT_ATTRIBUTE: string` (the same list joined with `,`, for `accept=` attributes)
  - `type CoverValidationError = 'coverTooLarge' | 'coverWrongType'`
  - `validateCoverFile(file: File): CoverValidationError | null`
  - `cardCoverErrorKey(error: CoverValidationError): string` → `` `landing.card.${error}` ``
  - `adminCoverErrorKey(error: CoverValidationError): string` → `` `landing.admin.errors.${error}` ``
  - `readCoverAsDataUrl(file: File): Promise<string>`

> Decision: `validateCoverFile` returns a stable reason code rather than a finished i18n key, because the two call sites (`AppCard` and `AdminAppForm`) need different key scopes. The two `*ErrorKey` helpers are the only translation mapping.

- [ ] **Step 1: Write the failing test**

```ts
// cover-upload.spec.ts
import { describe, expect, it } from 'vitest';
import {
  ACCEPTED_COVER_TYPES, COVER_ACCEPT_ATTRIBUTE, MAX_COVER_BYTES,
  adminCoverErrorKey, cardCoverErrorKey, readCoverAsDataUrl, validateCoverFile,
} from './cover-upload';

const file = (name: string, type: string, size = 8) =>
  new File([new Uint8Array(size)], name, { type });

describe('validateCoverFile', () => {
  it('accepts every advertised image type', () => {
    for (const type of ['image/png', 'image/jpeg', 'image/gif', 'image/webp']) {
      expect(validateCoverFile(file('a', type))).toBeNull();
    }
  });

  it('accepts a file exactly at the cap and rejects one byte over', () => {
    expect(validateCoverFile(file('a.png', 'image/png', MAX_COVER_BYTES))).toBeNull();
    expect(validateCoverFile(file('a.png', 'image/png', MAX_COVER_BYTES + 1))).toBe('coverTooLarge');
  });

  it('rejects SVG and unrecognized or empty MIME types as wrong type', () => {
    for (const type of ['image/svg+xml', 'image/bmp', '']) {
      expect(validateCoverFile(file('a', type))).toBe('coverWrongType');
    }
  });

  it('exposes a comma separated accept attribute of exactly the accepted types', () => {
    expect(COVER_ACCEPT_ATTRIBUTE).toBe('image/png,image/jpeg,image/gif,image/webp');
    expect(COVER_ACCEPT_ATTRIBUTE).toBe(ACCEPTED_COVER_TYPES.join(','));
  });

  it('maps reasons to the card and admin key scopes', () => {
    expect(cardCoverErrorKey('coverTooLarge')).toBe('landing.card.coverTooLarge');
    expect(adminCoverErrorKey('coverWrongType')).toBe('landing.admin.errors.coverWrongType');
  });
});

describe('readCoverAsDataUrl', () => {
  it('prefixes the base64 payload with the file MIME type', async () => {
    await expect(readCoverAsDataUrl(file('a.png', 'image/png'))).resolves.toMatch(/^data:image\/png;base64,[A-Za-z0-9+/=]+$/);
  });
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace gateway -- cover-upload.spec.ts`
Expected: FAIL — `Failed to resolve import "./cover-upload"`.

- [ ] **Step 3: Implement `cover-upload.ts`**

`readCoverAsDataUrl` resolves inside the `toBase64` callback and never rejects: `new Promise<string>(resolve => toBase64(file, base64 => resolve(\`data:${file.type};base64,${base64}\`)))`. `validateCoverFile` checks the type list first, then the size, so a 2 MB BMP reports `coverWrongType`.

- [ ] **Step 4: Run test to verify it passes**

Run: `npm run webapp:test --workspace gateway -- cover-upload.spec.ts`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/cover-upload.ts gateway/src/main/webapp/app/modules/landing/cover-upload.spec.ts
git commit -m "feat(landing): add cover upload validation helper"
```

---

### Task 2: Admin edit affordance on the card

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss`
- Modify: `gateway/src/main/webapp/i18n/en/landing.json` (inside the existing `landing.card` object, next to `"open"`)
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`

**Interfaces:**
- Consumes: `validateCoverFile`, `cardCoverErrorKey`, `CoverValidationError`, `COVER_ACCEPT_ATTRIBUTE` from Task 1.
- Produces: extends `AppCardProps` with
  - `canEdit?: boolean`
  - `onCoverChange?: (card: IAppCard, file: File) => void`

  and renders the button `.app-card-cover-edit` (`data-cy="appCardCoverEdit"`), the hidden input `input.app-card-cover-input` (`data-cy="appCardCoverInput"`, `type="file"`, `accept={COVER_ACCEPT_ATTRIBUTE}`), and the error paragraph `.app-card-cover-error` (`role="alert"`) inside `.app-card-cover-wrap`.

- [ ] **Step 1: Write the failing tests**

Add to the existing `describe('AppCard')` block in `app-card.spec.tsx`, and register these keys in that file's `translations` map: `'landing.card.editCover': 'Change cover image'`, `'landing.card.coverTooLarge': 'Choose an image of 1 MB or smaller'`, `'landing.card.coverWrongType': 'Choose a PNG, JPEG, GIF or WebP image'`.

```tsx
const pngFile = () => new File([new Uint8Array(8)], 'cover.png', { type: 'image/png' });

it('renders the cover edit button inside the cover wrap only when both props are provided', () => {
  const { container, rerender } = render(<AppCard card={baseCard} canEdit onCoverChange={() => undefined} />);
  const wrap = container.querySelector('.app-card-cover-wrap')!;
  const button = container.querySelector('.app-card-cover-edit') as HTMLButtonElement | null;
  expect(button).not.toBeNull();
  expect(button!.parentElement).toBe(wrap);
  expect(button!.getAttribute('aria-label')).toBe('Change cover image');

  rerender(<AppCard card={baseCard} onCoverChange={() => undefined} />);
  expect(container.querySelector('.app-card-cover-edit')).toBeNull();

  rerender(<AppCard card={baseCard} canEdit />);
  expect(container.querySelector('.app-card-cover-edit')).toBeNull();
});

it('calls onCoverChange with the card and file for a valid selection', () => {
  const onCoverChange = vi.fn();
  const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
  const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;
  expect(input.getAttribute('accept')).toBe('image/png,image/jpeg,image/gif,image/webp');

  const selected = pngFile();
  fireEvent.change(input, { target: { files: [selected] } });
  expect(onCoverChange).toHaveBeenCalledWith(baseCard, selected);
  expect(container.querySelector('.app-card-cover-error')).toBeNull();
});

it('shows the i18n error and does not call onCoverChange for an SVG', () => {
  const onCoverChange = vi.fn();
  const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
  fireEvent.change(container.querySelector('[data-cy="appCardCoverInput"]')!, {
    target: { files: [new File([new Uint8Array(8)], 'cover.svg', { type: 'image/svg+xml' })] },
  });
  expect(onCoverChange).not.toHaveBeenCalled();
  expect(screen.getByRole('alert').textContent).toBe('Choose a PNG, JPEG, GIF or WebP image');
});

it('allows the same file to be selected again after a rejection', () => {
  const onCoverChange = vi.fn();
  const { container } = render(<AppCard card={baseCard} canEdit onCoverChange={onCoverChange} />);
  const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;
  const selected = pngFile();

  fireEvent.change(input, { target: { files: [selected] } });
  fireEvent.change(input, { target: { files: [selected] } });
  expect(onCoverChange).toHaveBeenCalledTimes(2);
  expect(input.value).toBe('');
});

it('falls back to the default cover for an empty coverImageUrl', () => {
  const { container } = render(<AppCard card={{ ...baseCard, coverImageUrl: '' }} />);
  expect((container.querySelector('.app-card-cover') as HTMLImageElement).getAttribute('src')).toBe(DEFAULT_COVER_SRC);
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace gateway -- app-card.spec.tsx`
Expected: FAIL — `expect(received).not.toBeNull()` for the edit button; `onCoverChange` never called.

- [ ] **Step 3: Implement the affordance in `app-card.tsx`**

Add `const coverInputRef = useRef<HTMLInputElement>(null)` and `const [coverError, setCoverError] = useState<CoverValidationError | null>(null)`; enable the UI with `const coverEditable = canEdit === true && typeof onCoverChange === 'function'`. The change handler reads `event.target.files?.[0]`, clears `event.target.value` **before** validating (this is what makes a repeat selection fire), sets the error, and calls `onCoverChange(card, file)` only when validation returned `null`. Render the button (`type="button"`, `onClick={() => coverInputRef.current?.click()}`, `<FontAwesomeIcon icon="pencil-alt" aria-hidden="true" />` — `faPencilAlt` is already registered in `app/config/icon-loader.ts`, so register nothing new, `aria-label`/`title` from `translate('landing.card.editCover')`) as the first child of `.app-card-cover-wrap`, followed by the visually hidden `<input>` with `onChange={handleCoverSelected}` and `tabIndex={-1}`.

- [ ] **Step 4: Add the styles to `app-card.scss`**

Inside the existing `.app-card-cover-wrap` block, after its `&::after` rule, add `.app-card-cover-edit`: `position: absolute; top: 1.1rem; right: 1.25rem; z-index: 2;` (above the scrim), a 2rem circle, `background-color: rgba(var(--bs-body-bg-rgb), 0.85)`, `border: 1px solid var(--bs-border-color)`, `color: var(--bs-body-color)`, and `&:focus-visible { outline: 2px solid var(--bs-primary); outline-offset: 2px; }`. Add a sibling `.app-card-cover-error` rule: `margin: 0.25rem 0 0; font-size: 0.75rem; color: var(--bs-danger-text-emphasis);`.

- [ ] **Step 5: Add the three `landing.card` keys to `landing.json`**

`"editCover": "Change cover image"`, `"coverTooLarge": "Choose an image of 1 MB or smaller"`, `"coverWrongType": "Choose a PNG, JPEG, GIF or WebP image"`.

- [ ] **Step 6: Run test to verify it passes**

Run: `npm run webapp:test --workspace gateway -- app-card.spec.tsx`
Expected: PASS, all pre-existing tests plus the five new ones.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx gateway/src/main/webapp/i18n/en/landing.json
git commit -m "feat(landing): add admin cover edit affordance to app cards"
```

---

### Task 3: Thread the callback and persist via PATCH

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/widget-mode.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.tsx`
- Modify: `gateway/src/main/webapp/i18n/en/landing.json` (add `"coverUploadError"` to `landing.card`)
- Test: `gateway/src/main/webapp/app/modules/landing/widget-mode.spec.tsx`

**Interfaces:**
- Consumes: `AppCardProps` gains `canEdit`/`onCoverChange` (Task 2); `readCoverAsDataUrl` (Task 1); `partialUpdateEntity` from `app/entities/app-card/app-card.reducer`; `useAppDispatch`, `partialUpdateEntity.rejected`.
- Produces: identical optional props on the chain —
  - `AppCardGridProps`: `canEdit?: boolean`, `onCoverChange?: (card: IAppCard, file: File) => void`
  - `WidgetBoardProps`: `canEdit?: boolean`, `onCoverChange?: (card: IAppCard, file: File) => void`
  - internal `AppCardGridItem`/`CardSlot` props of the same names and types
  - `landing.tsx` local `handleCoverChange(card: IAppCard, file: File): Promise<void>`, which dispatches `partialUpdateEntity({ ...card, coverImageUrl })` (the whole entity, because `@Valid` on PATCH validates every `@NotNull` field)

- [ ] **Step 1: Write the failing widget-path test**

Add to `widget-mode.spec.tsx`, reusing that file's existing `card` fixture and the imported `emptyWidgetRail()` helper (`vi` and `fireEvent` are already imported in the vitest/testing-library imports). Define `const rail = emptyWidgetRail();` inside each test before rendering.

```tsx
it('threads canEdit and onCoverChange from WidgetBoard down to the card', () => {
  const onCoverChange = vi.fn();
  const rail = emptyWidgetRail();
  const { container } = render(
    <WidgetBoard
      cards={[card]}
      hasMore={false}
      loadMore={vi.fn()}
      rail={rail}
      isEditing={false}
      onRailChange={vi.fn()}
      onEditingChange={vi.fn()}
      canEdit
      onCoverChange={onCoverChange}
    />,
  );

  const input = container.querySelector('[data-cy="appCardCoverInput"]') as HTMLInputElement;
  expect(container.querySelector('.app-card-cover-edit')).not.toBeNull();

  const file = new File([new Uint8Array(8)], 'cover.png', { type: 'image/png' });
  fireEvent.change(input, { target: { files: [file] } });
  expect(onCoverChange).toHaveBeenCalledWith(card, file);
});

it('renders no cover edit affordance without canEdit', () => {
  const rail = emptyWidgetRail();
  const { container } = render(
    <WidgetBoard
      cards={[card]}
      hasMore={false}
      loadMore={vi.fn()}
      rail={rail}
      isEditing={false}
      onRailChange={vi.fn()}
      onEditingChange={vi.fn()}
      onCoverChange={vi.fn()}
    />,
  );
  expect(container.querySelector('.app-card-cover-edit')).toBeNull();
});
```

There is no `emptyRail` identifier in this spec; use the imported `emptyWidgetRail()` helper as shown. The existing `Harness` component hardcodes `WidgetBoard` props, so these two tests render `WidgetBoard` directly to pass the new optional props.

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace gateway -- widget-mode.spec.tsx`
Expected: FAIL — `.app-card-cover-edit` is `null` because `WidgetBoard` drops the props (TypeScript also rejects `canEdit`/`onCoverChange` at this point).

- [ ] **Step 3: Thread the props**

Add both optional props to `AppCardGridProps` and pass them in the destructuring; pass them from the `CardSlot` call site into `CardSlotProps`, then into `AppCardGridItem`, then onto `<AppCard canEdit={canEdit} onCoverChange={onCoverChange} …/>`. Add both to `WidgetBoardProps` and forward them to `<AppCardGrid … />`. Leave `WidgetShell` untouched, so widget bodies (`recently-added.tsx` etc.) keep rendering read-only cards with no affordance.

- [ ] **Step 4: Wire `landing.tsx`**

```tsx
const handleCoverChange = useCallback(
  async (card: IAppCard, file: File) => {
    if (card.id == null) {
      return;
    }
    try {
      const coverImageUrl = await readCoverAsDataUrl(file);
      // `@Valid` on PATCH validates every @NotNull field, so a two-key body would 400.
      // The feed card is a complete entity from the API; send it whole with the new cover.
      const result = await dispatch(partialUpdateEntity({ ...card, coverImageUrl }));
      setCoverError(partialUpdateEntity.rejected.match(result));
    } catch {
      setCoverError(true);
    }
  },
  [dispatch],
);
```

Add `const [coverError, setCoverError] = useState(false);` near the other `useState` calls and render, above `<WidgetBoard>`:

```tsx
{coverError ? (
  <div className="alert alert-danger" role="alert" data-cy="landingCoverError">
    {translate('landing.card.coverUploadError')}
  </div>
) : null}
```

Import `partialUpdateEntity` from `app/entities/app-card/app-card.reducer` and `readCoverAsDataUrl` from `./cover-upload`. Pass `canEdit={isAdmin}` and `onCoverChange={handleCoverChange}` to `<WidgetBoard>`. Do not touch the local `cards` state: the generated thunk refreshes `entities`, and the existing `mergeCards` effect replaces the card by id.

- [ ] **Step 5: Add the `landing.card.coverUploadError` key**

Value: `"Could not save the cover image. Try again."`.

- [ ] **Step 6: Run test to verify it passes**

Run: `npm run webapp:test --workspace gateway -- widget-mode.spec.tsx`
Expected: PASS, including the two new tests.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx gateway/src/main/webapp/app/modules/landing/widget-mode.tsx gateway/src/main/webapp/app/modules/landing/widget-mode.spec.tsx gateway/src/main/webapp/app/modules/landing/landing.tsx gateway/src/main/webapp/i18n/en/landing.json
git commit -m "feat(landing): persist admin cover changes through the widget grid"
```

---

### Task 4: Cover field in the Add Service dialog

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx`
- Modify: `gateway/src/main/webapp/i18n/en/landing.json` (`landing.admin.fields.coverImage`, and three `landing.admin.errors` keys)
- Test: `gateway/src/main/webapp/app/modules/landing/admin-app-form.spec.tsx`

**Interfaces:**
- Consumes: `validateCoverFile`, `adminCoverErrorKey`, `readCoverAsDataUrl`, `COVER_ACCEPT_ATTRIBUTE`, `CoverValidationError` (Task 1).
- Produces: no exported signature change; `AdminAppFormProps` stays `{ onClose: () => void; onCreated: () => void }`. New DOM: `<label htmlFor="landing-admin-cover">{translate('landing.admin.fields.coverImage')}</label>` and `<input id="landing-admin-cover" type="file" accept={COVER_ACCEPT_ATTRIBUTE} data-cy="adminAppCover" />`.

- [ ] **Step 1: Write the failing tests**

Add to `admin-app-form.spec.tsx`, next to the existing submit tests, and add the four new keys to its `translations` map (`landing.admin.fields.coverImage`: `'Cover image'`, plus the three `landing.admin.errors.cover*` strings).

```tsx
it('includes the chosen cover as a data URL in the POST body', async () => {
  renderForm();
  const file = new File([new Uint8Array(8)], 'cover.png', { type: 'image/png' });
  fireEvent.change(screen.getByLabelText('Cover image'), { target: { files: [file] } });
  fillRequiredFields('https://example.com');
  fireEvent.click(screen.getByText('Create service'));

  await waitFor(() => expect(postMock).toHaveBeenCalled());
  const [, body] = postMock.mock.calls.at(-1)!;
  expect(JSON.parse(body).coverImageUrl).toMatch(/^data:image\/png;base64,/);
});

it('omits coverImageUrl when no file is chosen', async () => {
  renderForm();
  fillRequiredFields('https://example.com');
  fireEvent.click(screen.getByText('Create service'));

  await waitFor(() => expect(postMock).toHaveBeenCalled());
  const [, body] = postMock.mock.calls.at(-1)!;
  expect(JSON.parse(body)).not.toHaveProperty('coverImageUrl');
});

it('rejects an SVG cover and blocks submission', async () => {
  renderForm();
  fireEvent.change(screen.getByLabelText('Cover image'), {
    target: { files: [new File([new Uint8Array(8)], 'cover.svg', { type: 'image/svg+xml' })] },
  });
  expect(screen.getByText('Choose a PNG, JPEG, GIF or WebP image')).toBeTruthy();
  fillRequiredFields('https://example.com');
  fireEvent.click(screen.getByText('Create service'));
  await waitFor(() => expect(postMock).not.toHaveBeenCalled());
});
```

- [ ] **Step 2: Run test to verify it fails**

Run: `npm run webapp:test --workspace gateway -- admin-app-form.spec.tsx`
Expected: FAIL — `Unable to find a label with the text of: Cover image`.

- [ ] **Step 3: Implement the field and the submit path**

Add `const [coverFile, setCoverFile] = useState<File | null>(null)`, `const [coverError, setCoverError] = useState<CoverValidationError | null>(null)` and `const [coverReadFailed, setCoverReadFailed] = useState(false)`. The change handler validates with `validateCoverFile`, stores the file only when valid, resets `event.target.value`, clears `coverReadFailed`, and renders the mapped error next to the label as `<p className="text-danger small" role="alert">`. That paragraph shows `translate(coverError ? adminCoverErrorKey(coverError) : 'landing.admin.errors.coverUploadError')` when either flag is set — `coverReadFailed` is the only path that uses the read-failure key. Place the label + input as direct children of `<ValidatedForm>` (it registers only direct children, and a bare `<input>` needs no registration), after the `description` field. In `saveEntity`, build `entity` as today and then `if (coverFile && !coverError) { entity.coverImageUrl = await readCoverAsDataUrl(coverFile); }` — assign the key only when a file is present, never `undefined`/`null`. Wrap that read in `try { … } catch { setCoverReadFailed(true); return; }` so a failing `FileReader` never submits a half-built entity.

- [ ] **Step 4: Add the four i18n keys**

`landing.admin.fields.coverImage`: `"Cover image"`; `landing.admin.errors.coverUploadError`: `"Could not read the cover image. Try another file."`; `landing.admin.errors.coverTooLarge`: `"Choose an image of 1 MB or smaller"`; `landing.admin.errors.coverWrongType`: `"Choose a PNG, JPEG, GIF or WebP image"`.

- [ ] **Step 5: Run test to verify it passes**

Run: `npm run webapp:test --workspace gateway -- admin-app-form.spec.tsx`
Expected: PASS, all pre-existing tests plus the three new ones.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/admin-app-form.tsx gateway/src/main/webapp/app/modules/landing/admin-app-form.spec.tsx gateway/src/main/webapp/i18n/en/landing.json
git commit -m "feat(landing): allow a cover image when adding a service"
```

---

### Task 5: Backend accepts a base64 cover

**Files:**
- Modify: `gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java` (the `coverImageUrl` field)
- Modify: `gateway/src/main/java/com/okta/developer/gateway/web/rest/AppCardResource.java` (`partialUpdateAppCard` parameter list)
- Modify: `gateway/src/main/resources/config/application.yml` (the `spring:` block)
- Test: `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardResourceIT.java` (new cases **and** the `partialUpdateAppCardWithPatch` body update)

**Interfaces:**
- Consumes: existing `AppCard.coverImageUrl(String)` fluent setter; existing `AppCardResourceIT.createEntity()` and its `appCard` fixture.
- Produces: `AppCard.coverImageUrl` annotated `@Size(max = 2_000_000)`; `partialUpdateAppCard` body parameter `@NotNull @Valid @RequestBody AppCard appCard`.

- [ ] **Step 1: Write the failing tests**

Add to `AppCardResourceIT` (imports already present: `MediaType`, `MockMvc`, `assertThat`). Use a deterministic base64 payload instead of a real image. Both bodies must be **complete** entities — `@Valid` (added in Step 4) validates every `@NotNull` field, so a `Map.of("id", …, "coverImageUrl", …)` body would be rejected as invalid before it reached the size check.

```java
private AppCard patchBodyWithCover(String cover) {
    AppCard patch = createEntity();
    patch.setId(appCard.getId());
    patch.setCoverImageUrl(cover);
    return patch;
}

@Test
void partialUpdateAppCardPersistsALargeDataUrlCover() throws Exception {
    appCard = appCardRepository.save(appCard).block();
    String cover = "data:image/png;base64," + "A".repeat(1_400_000);

    mockMvc
        .perform(
            patch(ENTITY_API_URL_ID, appCard.getId())
                .contentType(MediaType.valueOf("application/merge-patch+json"))
                .content(om.writeValueAsBytes(patchBodyWithCover(cover)))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.coverImageUrl").value(cover));

    AppCard stored = appCardRepository.findById(appCard.getId()).block();
    assertThat(stored).isNotNull();
    assertThat(stored.getCoverImageUrl()).isEqualTo(cover);
}

@Test
void partialUpdateAppCardRejectsACoverLongerThanTheEntityCap() throws Exception {
    appCard = appCardRepository.save(appCard).block();
    String tooLong = "A".repeat(2_000_001);

    mockMvc
        .perform(
            patch(ENTITY_API_URL_ID, appCard.getId())
                .contentType(MediaType.valueOf("application/merge-patch+json"))
                .content(om.writeValueAsBytes(patchBodyWithCover(tooLong)))
        )
        .andExpect(status().isBadRequest());

    AppCard stored = appCardRepository.findById(appCard.getId()).block();
    assertThat(stored.getCoverImageUrl()).isNull();
}
```

Also add one to the existing unauthenticated-blocked group, matching its neighbours' shape: PATCH with a data URL cover as a non-admin user must be `403` (proves the cover path did not open a write hole).

- [ ] **Step 2: Run tests to verify they fail**

Run (from repo root; Docker must be running):
`cd gateway; .\gradlew.bat integrationTest --tests "com.okta.developer.gateway.web.rest.AppCardResourceIT"`
Expected: FAIL — the 1.4 MB test errors with `DataBufferLimitException` (413/no body), and the over-long test returns `200` because PATCH has no `@Valid`.

- [ ] **Step 3: Raise the codec limit**

In `gateway/src/main/resources/config/application.yml`, under `spring:` (sibling of `liquibase`/`data`), add:

```yaml
  codec:
    max-in-memory-size: 4MB
```

- [ ] **Step 4: Add the entity cap and enable PATCH validation**

On `AppCard.coverImageUrl` add `@Size(max = 2_000_000)` next to the existing `@Column("cover_image_url")` (the file already imports `jakarta.validation.constraints.*`). In `AppCardResource.partialUpdateAppCard`, change the parameter to `@NotNull @Valid @RequestBody AppCard appCard`.

- [ ] **Step 5: Make the pre-existing partial-PATCH test satisfy `@Valid`**

`partialUpdateAppCardWithPatch` currently builds its body as `new AppCard()` with only `id` plus the changed fields, which leaves `title`, `targetUrl`, `addedDate`, `upvotes`, … null. With `@Valid` on PATCH that body now returns 400. Change its construction to start from the same fixture the persisted row came from:

```java
AppCard partialUpdatedAppCard = createEntity();
partialUpdatedAppCard.setId(appCard.getId());
```

then keep the existing `.description(...) … .setupMinutes(...)` chain and the rest of the test unchanged. `createEntity()` is exactly what `appCard` was initialised from (line 175, `appCard = createEntity();`), so `assertAppCardUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedAppCard, appCard), …)` still holds. Do not weaken the assertion; the point of the test is that unset-in-the-patch fields keep their persisted values, and `updateIfPresent` still guarantees that.

- [ ] **Step 6: Run tests to verify they pass**

Run: `cd gateway; .\gradlew.bat integrationTest --tests "com.okta.developer.gateway.web.rest.AppCardResourceIT"`
Expected: PASS — the two new cover tests, the updated `partialUpdateAppCardWithPatch`, and `fullUpdateAppCardWithPatch`, id-mismatch, missing-id and auth tests unchanged.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java gateway/src/main/java/com/okta/developer/gateway/web/rest/AppCardResource.java gateway/src/main/resources/config/application.yml gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardResourceIT.java
git commit -m "feat(app-card): accept and validate base64 cover payloads"
```

---

### Task 6: Schema widening, default covers, and seed data

**Files:**
- Create: `gateway/src/main/resources/config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml`
- Create: `gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml`
- Create: `gateway/src/main/webapp/content/images/landing-blog-cover.svg`
- Create: `gateway/src/main/webapp/content/images/landing-store-cover.svg`
- Modify: `gateway/src/main/resources/config/liquibase/master.xml` (after the `20261130120000_point_internal_cards_at_service_origins.xml` include)
- Test: `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardSeedIT.java`
- Test: `gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardCoverChangelogIT.java`

**Interfaces:**
- Consumes: `${clobType}` property already declared in `master.xml` (`value="clob" dbms="postgresql"`, Liquibase maps it to Postgres `text`); existing seed rows `service_key = 'blog'` and `service_key = 'store'`; `AppCardRepository`.
- Produces: changelog files and changeset ids `20261130130000-1`, `20261130131000-1`, `20261130131000-2`; asset paths `/content/images/landing-blog-cover.svg` and `/content/images/landing-store-cover.svg`.

- [ ] **Step 1: Write the failing seed assertions**

In `AppCardSeedIT`, replace `assertThat(blog.getCoverImageUrl()).isNull();` with
`assertThat(blog.getCoverImageUrl()).isEqualTo("/content/images/landing-blog-cover.svg");`
and `assertThat(store.getCoverImageUrl()).isNull();` with
`assertThat(store.getCoverImageUrl()).isEqualTo("/content/images/landing-store-cover.svg");`.

- [ ] **Step 2: Write the failing changelog IT**

`AppCardCoverChangelogIT` runs two cases against the same `@IntegrationTest` Postgres container. Autowire `AppCardRepository`, `DataSource` and `DatabaseClient`.

```java
private Liquibase liquibaseFor(String changelog) throws Exception {
    return new Liquibase(changelog, new ClassLoaderResourceAccessor(),
        new JdbcConnection(dataSource.getConnection()));
}
```

- `coverColumnAcceptsAndReturnsMoreThan255Characters`: save an `AppCard` with a 200_000-character `coverImageUrl`, read it back, assert equality; then query `information_schema.columns` for `table_name = 'app_card' AND column_name = 'cover_image_url'` and assert `data_type` is `text`.
- `enlargingChangelogRollsBackAfterClearingUploads`: set the blog row's cover to a 10_000-character value via the repository, then `liquibaseFor("config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml").rollback(1, new Contexts())`; assert the blog row's cover is `null` (clearing step ran) and `character_maximum_length` is `255`; then `.update(new Contexts())` on that same Liquibase instance restores the wide column, and `.update(new Contexts())` on `.../20261130131000_seed_default_app_card_covers.xml` restores the default URLs.
- `seedRollbackKeepsAnAdminUploadedCover`: set the blog cover to a data URL, run `rollback(1, new Contexts())` on the seed changelog, assert the data URL survives (the rollback `WHERE` matches only the seeded path); then re-apply with `update`.

Each Liquibase instance is pointed at exactly one changelog file, so `rollback(1)` only touches that file's changeset and never the global last changeset.

- [ ] **Step 3: Run tests to verify they fail**

Run: `cd gateway; .\gradlew.bat integrationTest --tests "*AppCardSeedIT" --tests "*AppCardCoverChangelogIT"`
Expected: FAIL — `AppCardSeedIT` sees `null` covers; `AppCardCoverChangelogIT` fails to compile/run against a 255-character column.

- [ ] **Step 4: Add the enlargement changelog**

```xml
<changeSet id="20261130130000-1" author="jhipster">
    <modifyDataType tableName="app_card" columnName="cover_image_url" newDataType="${clobType}"/>
    <rollback>
        <sql>UPDATE app_card SET cover_image_url = NULL</sql>
        <modifyDataType tableName="app_card" columnName="cover_image_url" newDataType="varchar(255)"/>
    </rollback>
</changeSet>
```

Use the same `databaseChangeLog` header block as `20261130120000_point_internal_cards_at_service_origins.xml`. Add a comment explaining that the clearing step is what keeps the shrink executable after uploads.

- [ ] **Step 5: Add the seed changelog**

Two changesets, each an `<update tableName="app_card">` with `<column name="cover_image_url" value="..."/>` and `<where>service_key = 'blog'</where>` / `'store'`. Rollbacks use `<column name="cover_image_url" valueComputed="NULL"/>` with the `WHERE` widened to `service_key = 'blog' AND cover_image_url = '/content/images/landing-blog-cover.svg'` (same for store) so a rolled-back seed never deletes an admin upload.

- [ ] **Step 6: Register both changelogs**

In `master.xml`, immediately after the `20261130120000_point_internal_cards_at_service_origins.xml` include, add the 130000 include then the 131000 include, both with `relativeToChangelogFile="false"`.

- [ ] **Step 7: Add the two SVG assets**

Each file: `viewBox="0 0 480 160"`, `role="img"`, `aria-hidden="true"`, `focusable="false"`, one `linearGradient` background (`#0d6efd` at 0.28 → `#6ea8fe` at 0.10 for blog, `#198754` at 0.28 → `#75b798` at 0.10 for store) and three or four abstract shapes: blog = stacked rounded rectangles with short horizontal rules (post cards); store = three overlapping rounded squares plus a handle arc (product boxes/bag). No `<text>` elements, no external references, no scripts.

- [ ] **Step 8: Run tests to verify they pass**

Run: `cd gateway; .\gradlew.bat integrationTest --tests "*AppCardSeedIT" --tests "*AppCardCoverChangelogIT"`
Expected: PASS, 5 tests (2 seed + 3 changelog).

- [ ] **Step 9: Commit**

```bash
git add gateway/src/main/resources/config/liquibase/changelog/20261130130000_enlarge_app_card_image_urls.xml gateway/src/main/resources/config/liquibase/changelog/20261130131000_seed_default_app_card_covers.xml gateway/src/main/resources/config/liquibase/master.xml gateway/src/main/webapp/content/images/landing-blog-cover.svg gateway/src/main/webapp/content/images/landing-store-cover.svg gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardSeedIT.java gateway/src/test/java/com/okta/developer/gateway/web/rest/AppCardCoverChangelogIT.java
git commit -m "feat(app-card): widen cover column and seed default covers"
```

---

### Task 7: Full verification

**Files:** none (fix-ups only if a check fails).

- [ ] **Step 1: Frontend suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS, no snapshot or act() warnings introduced by the new tests.

- [ ] **Step 2: Backend suite** (Docker required)

Run: `npm run backend:unit:test --workspace gateway`
Expected: PASS. If a failure names an entity-validation message, confirm it comes from `@Size(max = 2_000_000)` rather than an unrelated constraint.

- [ ] **Step 3: Formatting**

Run: `npm run prettier:check`
Expected: PASS. If it flags the new plan/JSON/TS files (not the unrelated dirty docs), run `npx prettier --write` on exactly those paths.

- [ ] **Step 4: Manual check**

Start the stack, sign in as an admin, and confirm: Blog and Store cards show their new distinct covers; the Add Service dialog accepts a PNG and the new card shows it after reload; the card overlay pencil replaces a cover and the new image survives a page reload and a pagination scroll.

- [ ] **Step 5: Confirm the CSP assumption**

Re-read `gateway/src/main/resources/config/application.yml` and confirm the `Content-Security-Policy` still contains `img-src 'self' data:`; add no config change if it does.

- [ ] **Step 6: Commit any fix-ups**

```bash
git add -A gateway
git commit -m "chore(app-card): fix cover upload verification findings"
```

---

## Self-Review

**1. Spec coverage**

| Spec requirement | Task |
| --- | --- |
| Optional cover upload in Add Service | 4 |
| Admin-only edit action at top-right of the cover | 2 (UI), 3 (`canEdit={isAdmin}`) |
| Persist via base64 data URL in `cover_image_url` | 1, 3, 5 |
| Distinct default covers for Blog and Store | 6 (assets + seed changelog) |
| Reads authenticated, writes `ROLE_ADMIN` | 5 (403 test), unchanged elsewhere |
| i18n-only strings, `en` only | 2, 3, 4 |
| `20261130130000_enlarge_app_card_image_urls.xml` + rollback that clears first | 6 |
| `20261130131000_seed_default_app_card_covers.xml` after the enlargement | 6 |
| `spring.codec.max-in-memory-size: 4MB` | 5 |
| `@Size(max = 2_000_000)` and `@Valid` on PATCH | 5 |
| `MAX_COVER_BYTES`, `ACCEPTED_COVER_TYPES`, `validateCoverFile`, `readCoverAsDataUrl` | 1 |
| `canEdit`/`onCoverChange`, `.app-card-cover-edit`, hidden input, `alt=""` preserved | 2 |
| Threading `landing.tsx` → `WidgetBoard` → `widget-mode.tsx` → `AppCardGrid` → `AppCard` | 3 |
| `partialUpdateEntity` persistence + failure alert | 3 |
| SCSS above the `::after` scrim, focus-visible ring | 2 |
| `AppCardSeedIT` updated | 6 |
| `AppCardResourceIT` long/short PATCH cases | 5 |
| Liquibase widening + rollback + seed changelog exercised by ITs | 6 |
| Verification commands | 7 |

Non-goals confirmed absent: no avatar work, no multipart, no upload directory, no BLOB table, no processing, no public path, no date-format fix.

**2. Step scan.** Every step names a file, a symbol or a command with the expected result. No "handle edge cases"/"add validation" placeholders. Function bodies appear only where the signature and tests leave a real choice (the change handler's `value` reset, the rollback SQL, the SVG contents). One ripple is called out explicitly rather than left implicit: `@Valid` on PATCH also re-validates `partialUpdateAppCardWithPatch`'s partial body, so Task 5 Step 5 updates that body instead of asserting the old test stays green.

**3. Type consistency.** `canEdit: boolean` / `onCoverChange: (card: IAppCard, file: File) => void` are identical on `AppCardProps`, `AppCardGridProps`, `WidgetBoardProps`, and the two internal grid props. `CoverValidationError = 'coverTooLarge' | 'coverWrongType'` is the only return type of `validateCoverFile` and the only constructor argument for `cardCoverErrorKey`/`adminCoverErrorKey`, whose outputs match the eight i18n keys added in Tasks 2–4 (`landing.card.editCover`, `landing.card.coverUploadError`, `landing.card.coverTooLarge`, `landing.card.coverWrongType`, `landing.admin.fields.coverImage`, `landing.admin.errors.coverUploadError`, `landing.admin.errors.coverTooLarge`, `landing.admin.errors.coverWrongType`).

**4. Review Focus.** The five listed input classes each have a named test in the owning task (1, 1, 2, 5, 2). The seed-rollback preservation case also has its own IT in Task 6.

**5. Proportion.** Six implementation tasks, one verification task; code blocks are signatures, test assertions and two small XML changesets. No product file is reproduced in full.
