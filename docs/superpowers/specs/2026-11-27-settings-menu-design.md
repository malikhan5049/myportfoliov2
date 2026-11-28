# Design: Settings menu with theme switcher

Date: 2026-11-27
Branch: `feature/theme-toggle`
Status: Approved (short design)

## Intent and why

The theme toggle is currently a bare rail dropdown (`ThemeMenu`) listing
light / dark / system as text items. The user wants it moved into a new
**Settings** menu styled like Discord's user popover: a "Theme" section
with a segmented moon/sun/system icon switcher at the top, menu items
below — with **Log out** absorbed from the Account menu so the rail
stays tidy.

## Goals

- Replace `ThemeMenu` with a `SettingsMenu` rail item (gear icon,
  "Settings" tooltip) using the existing `NavDropdown` flyout.
- Flyout content:
  - "Theme" label + 3-way segmented icon toggle
    (moon-stars / sun / circle-half), active option highlighted.
  - Divider, then **Log out** (only when authenticated), moved from
    `AccountMenu`. `AccountMenu` keeps its login item for signed-out
    visitors.
- Reuse the existing `useTheme()` context unchanged (localStorage key
  `portfolio-theme`, values `light|dark|system`, `data-bs-theme`
  attribute, pre-paint boot script in `index.html`).
- Styling in `header.scss` matching the existing dark flyout
  (`$flyout-bg`) with the segmented-control look from the reference
  image.
- i18n: add `global.menu.settings.main` to
  `gateway/src/main/webapp/i18n/en/global.json`; reuse existing theme
  and logout keys (en is the only locale).
- Tests: update the existing `ThemeMenu` Vitest spec to cover the new
  menu — segmented toggle calls `setTheme('light'|'dark'|'system')`;
  logout item present only when authenticated.

## Non-goals / anti-goals

- No Payment & Subscription / Boost manager / Advertise placeholders —
  no dead links.
- No new routes or pages (no Settings/Appearance pages yet).
- No changes to theme persistence, `ThemeProvider`, or the boot script.
- Gateway app only — the rail lives in its shell; `blog`/`store` keep
  their standalone `theme.tsx` copies.

## Approaches considered

1. **Theme + existing items only (chosen):** Theme switcher on top plus
   Log out moved in; no dead links. Chosen because the app has no
   settings pages yet and placeholder items would be non-functional.
2. **Full replica of the reference screenshot:** visually identical but
   includes non-functional placeholder items. Rejected: dead links.
3. **Theme-only panel:** theme switcher in a styled panel, Account menu
   untouched. Rejected: misses the requested Settings menu and leaves
   logout in a barely-used Account menu.

## Constraints

- Sidebar is a 64px icon rail; all menus are react-bootstrap
  `NavDropdown` flyouts opening right (`drop="end"`,
  `menu-components.tsx`). The new menu must follow that pattern.
- Bootstrap 5.3 color modes (`data-bs-theme`); bootstrap-icons for
  moon-stars / sun / circle-half / sign-out-alt.
- Every UI string gets an i18n key (repo convention).

## What's left to the builder

- Exact markup/classes for the segmented control within the flyout.
- Whether the `SettingsMenu` renders for unauthenticated users
  (proposal: yes, theme section only — login stays in AccountMenu).
- Placement of the logout item relative to the divider per the
  reference image.
