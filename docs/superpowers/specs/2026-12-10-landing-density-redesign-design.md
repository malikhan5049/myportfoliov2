# Landing density redesign — design

Date: 2026-12-10
App: `gateway` (microfrontend shell)
Scope: `gateway/src/main/webapp/app/modules/landing/`
Visual reference: `docs/superpowers/specs/2026-12-10-landing-redesign-options.html`, option **A** with the revised card. Static screenshots: `docs/superpowers/specs/2026-12-10-mockup-a.png` and `-today.png`.

## Intent and why

The service catalog is opened daily, but most of the screen is spent on chrome rather than on services. Measured on the user's screenshot (1920px wide, 3-up at `xl`), the first card begins roughly 45% of the way down the viewport. By comparison the feed-style site the user referenced (daily.dev) starts content at ~12%.

The complaint is not that any single element is ugly. It is that three individually reasonable blocks — a marketing-sized hero, a carded toolbar, and a tall card that dedicates ~40% of its height to a decorative gradient thumbnail — stack into a page where 60–70% of a card row is visible.

A `compact` density setting already exists, and its entire implementation is one rule (`landing.scss:128-130`) changing `--bs-gutter-y` from `1.25rem` to `0.5rem`. Nothing about card padding, title size, tag count, cover height or toolbar rhythm responds to it. The setting is effectively cosmetic, so the redesign must make it real.

The second complaint, from reviewing the first mockup, was crowding rather than raw height: the title, subtitle, search field, classification chips and three buttons were all fighting inside a single 56px row, and the shell's DEVELOPMENT ribbon sat on top of "+ Add service". Density must therefore come from **removing chrome and giving the remaining elements their own bands**, not from squeezing more into one line.

The third, from reviewing the second mockup, was the card's bottom row: a status label on the left and a partial-width cover on the right. The cover should own the full width, and status belongs elsewhere.

## Goals

- More of the page dedicated to services, without resorting to a global scale-down.
- Clear vertical rhythm: each group of controls gets its own band, with real gaps between bands.
- The dense layout is what a user sees on first load.
- Every removed affordance either disappears for a reason or stays reachable.
- Nothing the catalog does today stops working: bookmark, kebab menu (internal + external links), the engagement footer (upvote, comments, copy link, impressions), customize/drag mode, cover editing, the down/not-running state, admin "Add service".

## Non-goals

- No shell/navigation redesign (sidebar, header, `AppShell`).
- No change to the column count. Three-across at `xl` (`col-xl-4`) stays.
- No card/table view switch. The i18n keys `landing.bar.view`, `viewCards`, `viewTable` (`landing.json:10-15`) are dead and stay dead; they belong to the deferred daily-first restructure.
- No server-side persistence of user preferences. Storage remains `localStorage` under `portfolio-landing-settings` (`settings-drawer.tsx:7-8`).
- No new locales. `gateway/src/main/webapp/i18n/` contains only `en`.
- No new component library. Bootstrap 5.3.8 + react-bootstrap + SCSS.
- **No new status states.** Healthy services keep rendering nothing; only `DOWN` and `NOT_RUNNING` produce a pill.

## Anti-goals

- Shrinking everything ~15% to buy one extra row. Density must come from removing chrome.
- Collapsing unrelated controls into one visual row to save height. That is the failure mode the first mockup was rejected for.
- Making the status pill visually recessive. It is the single most important thing on the page when it appears; it must stay fully coloured even on a grayscaled card.
- Letting the click overlay swallow any interactive control. A card you can open is not worth a "copy link" that navigates instead.
- Breaking customize mode. `app-card-grid.tsx:131-150` puts `role="button"`, `tabIndex` and `onClickCapture` on `.landing-slot` while editing; whole-card click must not fight it.

## Approaches considered

**A. Chrome diet only.** Compact header row and a folded toolbar; cards untouched apart from whole-card click. Cheapest and lowest risk, but the covers remain the largest consumer of vertical space, so the gain is about one card row.

**B. Chrome diet plus a real density mode.** *Chosen.* A, plus genuine compact overrides for card padding, title size, tag count, meta line and cover height. Comfortable keeps today's appearance for anyone who prefers it.

**C. Daily-first restructure.** B, plus classifications promoted out of the toolbar into a tab strip and the card/table switch that the i18n keys already stub. Closest to the reference site, but it changes navigation the shell owns and the user wants the density win first. Deferred, not rejected.

## Decisions made with the user

- **Approach B.**
- **Top area is option A — stacked bands**: a title band, then a toolbar band. Not one merged row.
- **Dense is the default for everyone.**
- **Three cards across at `xl`**, unchanged — wider cards over a fourth column.
- **The card body is clickable**, with the kebab, bookmark, "Open service", cover-edit and the engagement footer protected from triggering navigation.
- **The cover owns the full card width** as a short strip at the bottom.
- **Status moves into the card header**, immediately after the INTERNAL/EXTERNAL badge.
- **Warning-only**: the header shows a pill only for `DOWN` / `NOT_RUNNING`. Healthy cards stay silent, as today.
- Rejected during mockup review: a single 56px band, 4-up cards, the micro-sized title, a status label sharing the bottom row with a 62%-width cover, and an always-on healthy-state indicator.

## The design

### 1. The top area becomes two bands

Markup: wrap the existing `<header className="landing-header">` (`landing.tsx:235-238`) and `<LandingBar>` in a new `div.landing-topbar`.

```
Service catalog                                        ← band 1: title + subtitle
Every service your account can reach, in one place

┌──────────────────────────────────────────────────────────────────────┐
│ [search……………………]  All · Data · Platform  │  ⛶ Show widgets  ⚙ Display  │  ← band 2
│                                          │  settings   [+ Add service] │
└──────────────────────────────────────────────────────────────────────┘
```

The wrapper is **density-dependent**, because comfortable must stay visually identical:

- **Comfortable**: `.landing-topbar` is `display: block`. The existing `.landing-header { margin-bottom: 1.5rem }` (`landing.scss:5`) and `.landing-bar { margin-bottom: 1.75rem }` (`landing.scss:32`) apply untouched. Net spacing is exactly today's.
- **Compact**: `.landing-topbar` becomes `display: flex; flex-direction: column; gap: 1rem; margin-bottom: 1rem`, and both children's own bottom margins are zeroed (`margin-bottom: 0`). Without that, the gap and the old margins compound to 2.5rem.

Band 1 content:

- An `h1` at `clamp(1.5rem, 1.2rem + 0.9vw, 1.75rem)` (down from `clamp(2rem, …, 3rem)`), weight 800, gradient retained.
- The subtitle stays visible at `0.9375rem`.
- **Ribbon clearance**: in compact the whole `.landing-topbar` carries `padding-right: 4.5rem`, because the shell's DEVELOPMENT ribbon occupies the top-right corner and, once the hero shrinks, overlaps the toolbar. Padding the toolbar band rather than the header is what makes this work — in the mockup the header rule was not enough. Measure the real ribbon before trusting `4.5rem`.

Band 1 + gap + band 2 ≈ 155px at `xl`, against ≈230px today.

### 2. The toolbar keeps a card, but a slim one

Today's `.landing-bar` is a `1.25rem`-radius card with `0.75rem` padding and a large shadow. Compact keeps a contained band — it is what separates the filters from the grid — but reduces it: `1rem` radius, `0.625rem` padding, no drop shadow.

Sizing, all in compact: the search control drops from `2.75rem` to `2.5rem`, chips tighten from `0.4rem 0.9rem` to `0.3rem 0.7rem`, and **the three action buttons drop from `2.75rem` to `2.5rem`**. The buttons matter: `.landing-bar` aligns items at `flex-end` (`landing.scss:31`) and the tallest child defines the band height, so leaving them at `2.75rem` would negate the saving.

Comfortable keeps the current carded bar exactly as it is.

**The action group needs a wrapper.** The three buttons are direct children of `.landing-bar` in `landing-bar.tsx` (search at `:43-51`, widgets button `:72`, settings `:83`, add-service `:94`); there is no `.bar-actions` element today. Add a `div.landing-bar-actions` around them, carrying `display: flex; gap: 0.5rem; margin-left: auto; padding-left: 0.75rem; border-left: 1px solid var(--app-outline)` in compact, so the actions read as their own group. Two children are conditional — the widgets button (`:70-80`) and Add service, admin-only (`:93-101`) — so the divider sits on the wrapper, not on a specific button, and the wrapper must render correctly with one, two or three children.

The classifications stay as chips rather than becoming tabs; tab-stripping them is approach C.

### 3. The density switch becomes real

The base rules stay as they are today (= comfortable), and `landing--compact` grows real overrides. This keeps the selector shape that `landing.spec.tsx:484-490` pins, and means comfortable needs no new block.

Compact overrides:

| Element | Comfortable (base) | Compact |
|---|---|---|
| `.landing` top padding | `1.75rem` | `1.25rem` |
| `.landing-topbar` | `display: block`, children keep their margins | flex column, `gap: 1rem`, `margin-bottom: 1rem`, children margins zeroed, `padding-right: 4.5rem` |
| Title | `clamp(2rem, 1.4rem + 2vw, 3rem)` | `clamp(1.5rem, 1.2rem + 0.9vw, 1.75rem)` |
| Subtitle | `1.0625rem` | `0.9375rem`, still visible |
| `.landing-bar` | radius `1.25rem`, padding `0.75rem`, shadow | radius `1rem`, padding `0.625rem`, no shadow |
| Search / action buttons height | `2.75rem` | `2.5rem` |
| Grid gutter | `1.25rem` both axes | `1rem` both axes |
| Columns at `xl` | 3 | 3 (unchanged) |
| Card header padding | `1rem 1rem 0.5rem` | `0.875rem 0.875rem 0.375rem` |
| Avatar | `2.25rem` | `2rem` |
| Title band `min-height` | `4rem` | `2.75rem` |
| Card title | `1.5rem` | `1.25rem`, line-clamp 2 |
| Tags | all | 2 + `+N` overflow |
| "Added … · N min setup" | shown | hidden |
| Status pill | in the title band, above the title | in the header, after the source badge |
| Cover | `aspect-ratio: 16/9`, full width | full width, fixed `height: 4.75rem` |
| Footer padding | `0.5rem 0.75rem 0.75rem` | `0.5rem 0.625rem 0.625rem` |

**The gutter value replaces, it does not add.** The existing compact rule (`landing.scss:128-130`) sets `--bs-gutter-y: 0.5rem`; that declaration is edited to `1rem` (both axes), not supplemented.

The compact cover is a **fixed height, not an aspect ratio**. At 3-up a ~580px card makes 3:1 about 195px tall, which defeats the point; a fixed `4.75rem` keeps the strip identical whatever the card width. This differs from the earlier draft, which used `aspect-ratio: 3/1` with a `max-height` cap — the fixed height is simpler and cannot be defeated by a wide card.

No `widgetSpans()` change is needed, since the column count is unchanged.

### 4. The status pill moves into the header

Today the pill is the first child of `.app-card-title-band`, above the `<h3 className="app-card-title">` (`app-card.tsx:115-131`). It renders only for `DOWN` or `NOT_RUNNING`; `UP` and `undefined` render nothing (`:116`).

It moves to the last element of `<header className="app-card-header">`, immediately after the source badge and before the actions cluster (`app-card.tsx:94-113`). Rationale: it reads as part of the service's identity, it survives narrow cards, and it removes the reason the title band carries `min-height: 4rem` — the band's own comment (`app-card.scss:189-191`) says that height exists to fit the pill above the title. The band drops to `2.75rem` in compact, still tall enough for a two-line title.

Constraints on the move:

- Keep the `.app-card-status` and `data-cy="appCard-status"` attributes; `app-card.spec.tsx:258-279` selects on them.
- **The grayscale rule must be reapplied per element.** `.app-card--down` / `.app-card--not-running` currently apply `filter: grayscale()` to `.app-card-header` as a whole (`app-card.scss:524-529`), with a comment at `:518-519` stating the pill must stay fully opaque. A child cannot escape a parent's filter, so once the pill lives inside the header that comment is violated. The filter must instead be applied to `.app-card-avatar-wrap`, `.app-card-source-badge` and `.app-card-actions` individually, leaving `.app-card-status` untinted. The same applies to the tags, meta and cover-wrap selectors in that block, which are unaffected by the move.
- The article-level modifiers `.app-card--down` (solid red border) and `.app-card--not-running` (dashed border) and the link-disabling rules (`app-card.scss:560-590`) are unchanged.

Behaviour is otherwise identical: no new states, no polling, no change to `use-service-status.ts`. `UP` still renders nothing.

### 5. Whole-card click, with every control protected

**Not `.stretched-link`.** The title anchor is the obvious carrier, but `.app-card-title` sets `overflow: hidden` to make `-webkit-line-clamp: 2` work (`app-card.scss:202-212`), and an `::after` overlay inside a clipped ancestor is clipped with it — the card would only be clickable over the title text. The overlay has to live at card level.

So `AppCard` renders a dedicated hitbox anchor as the first child of `<article>`:

```jsx
<a className="app-card-hitbox" {...linkProps} tabIndex={-1} aria-hidden="true" data-cy="appCardHitbox" />
```

- `position: absolute; inset: 0; z-index: 1` against `.app-card`'s existing `position: relative` (`app-card.scss:8`).
- **Real anchor semantics survive**: middle-click and right-click → open in a new tab, because it is a genuine `<a>`.
- It carries `tabIndex={-1}` and `aria-hidden="true"` so it is not a second tab stop and not a second entry in the screen-reader link list. The visible title link remains the accessible affordance.
- `linkProps` gives it the same `href`/`target`/`rel`, and for `NOT_RUNNING` the same `aria-disabled` with no `href`, so a stopped card is not clickable.

- Everything interactive gets `position: relative; z-index: 2` so it sits above the overlay (`z-index: 1`):
  - `.app-card-actions` — Open service, bookmark, kebab.
  - the cover-edit button (`app-card.tsx:164-173`).
  - **the whole engagement footer** — upvote, comments toggle, downvote, copy link, impressions (`card-footer.tsx:91-150`) and the comment form (`:181-191`). Engagement is on by default (`landing-settings.ts:26 showEngagement: true`), so without this, clicking "upvote" would open the service in a new tab. Raising the entire footer is deliberate: its non-button text becomes a dead zone for card click, which is cheaper and more predictable than targeting individual children.
  - The cover itself stays *below* the overlay, so clicking the thumbnail still opens the card.
- `.app-card` gains `cursor: pointer`; nothing inside the actions or footer does.
- Customize mode keeps priority because `.landing-slot` handles `onClickCapture` and calls both `preventDefault()` and `stopPropagation()` (`app-card-grid.tsx:132-135`), which fires before the link.

In compact the "Open service" pill is dropped and the card itself becomes the affordance. Bookmark and kebab remain. This is the author's call; it is reversible without affecting the rest of the design.

### 6. The tag cap is CSS, not a new prop

`app-card.tsx:97-119` renders every parsed tag, `AppCard` has no density prop, and its only call site (`app-card-grid.tsx:100-110`) passes none. Threading density through would change the component API and touch `app-card.spec.tsx:101`, which renders `AppCard` standalone.

Instead: always render the overflow chip (`+N`, where `N` is the number of tags beyond the second) plus all tags, and let CSS decide.

- Compact hides the third tag onward and shows the overflow chip.
- Comfortable hides the overflow chip and shows everything.

`AppCard`'s props are unchanged; the only visible difference in a standalone render is one extra hidden element.

### 7. Default flips, existing choices respected

`DEFAULT_LANDING_SETTINGS.density` (`landing-settings.ts:22`) changes `'comfortable'` → `'compact'`. Nothing else changes.

The drawer only writes `portfolio-landing-settings` on an explicit Save (`settings-drawer.tsx:70-76`, `:114-118`), and `normalizeSettings` falls back to the default for a missing or invalid value (`:44-48`). Therefore anyone who has ever saved a preference keeps it, and everyone else gets dense from now on. No storage key bump and no migration flag — a saved choice is a stated choice.

The density value is hardcoded in four places and all four must agree: `LandingDensity` (`landing-settings.ts:1`), `isDensity` (`settings-drawer.tsx:20`), `DEFAULT_LANDING_SETTINGS` (`landing-settings.ts:22`), and the radio list (`settings-drawer.tsx:176-177`). The i18n labels already exist (`landing.settings.densityComfortable` / `densityCompact`, `landing.json:106-107`).

### 8. Tests the change breaks, and how they are fixed

- `app-card.spec.tsx:281-295` asserts the pill is the title band's first child and precedes the heading. The pill now lives in the header — assert it follows the source badge instead, keeping the `data-cy="appCard-status"` selector so the `:258-279` colour/text assertions stand unchanged.
- `settings-drawer.spec.tsx:141-156` renders the drawer with no `settings` prop, falls back to the default (`:63`) after `localStorage.clear()` (`:104`), and asserts Comfortable is checked after a cancel (`:153-154`). Both assertions fail once the default is compact. Fix: pass an explicit comfortable `settings` prop so the test pins the behaviour it is about, not the default.
- `landing.spec.tsx:313-327` clicks the compact radio, which becomes a no-op once compact is already selected. Fix: reverse it — switch to comfortable and back.
- `landing.spec.tsx:484-490` only asserts the selector shape of the compact rule and survives unchanged, provided the edited rule keeps the `&.landing--compact` form.

## Calls the author made

- Compact cover is a fixed `4.75rem` strip at full width, not an aspect ratio.
- Action buttons drop to `2.5rem` in compact; without it the band does not shrink.
- The engagement footer is raised whole, rather than child by child.
- Tag overflow is CSS-only; no `AppCard` prop.
- The compact gutter becomes `1rem` both axes, superseding the old `0.5rem` vertical value.
- "Open service" is dropped in compact.
- The title band's `min-height` becomes `2.75rem` rather than being removed outright, to keep two-line titles aligned across a row.

## Left to the builder

- Exact spacing within the ranges above, and how bands 1 and 2 behave between `md` and `xl` (the current layout is 1/2/3 across `col-12 / md-6 / xl-4`).
- The real geometry of the DEVELOPMENT ribbon, and therefore the exact `padding-right` in compact. Do not copy `4.5rem` blindly — measure it in the running build.
- How the `+N` overflow chip reads for a service with exactly two tags, and whether it should render at all in that case.
- How the overflow chip behaves on hover/focus and whether it reveals the hidden tags.
- Whether the hidden "Added … · N min setup" stays in the DOM for screen readers or is removed for compact.
- Whether the subtitle wraps or truncates below `~1024px`.
- What happens to the header row when the status pill, a long service name and both icons compete below `md`.
- Test names and file placement, following the existing `*.spec.tsx` / `*.spec.ts` conventions.

## Verification

- `npm run webapp:test --workspace gateway` — Vitest. Must be updated: `app-card.spec.tsx:281-295`, `settings-drawer.spec.tsx:141-156`, `landing.spec.tsx:313-327`. New coverage: default density is compact; the compact overrides exist and are scoped under `landing--compact`; the hitbox anchor carries the same `href` as the title link and is not a tab stop; the engagement footer sits above the hitbox; the down/not-running pill is not grayscaled.
- `npm run prettier:check` from the repo root for the changed SCSS/TSX.
- Manual check at 1280 and 1920 in both densities, in customize mode, with the kebab open, with the engagement footer visible, with a `not running` card present, and with the DEVELOPMENT ribbon in the top-right.
