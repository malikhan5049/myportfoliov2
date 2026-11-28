# Settings Menu with Theme Switcher Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the sidebar's bare `ThemeMenu` dropdown with a Discord-style **Settings** flyout: a "Theme" section with a segmented moon/sun/system icon switcher on top and **Sign out** below (moved out of the Account menu).

**Architecture:** New `SettingsMenu` React component in the gateway's menu folder, built on the existing `NavDropdown` rail-flyout wrapper and the existing `useTheme()` context (unchanged). Styling extends the existing `.jh-rail-flyout` SCSS in `header.scss`. `AccountMenu` becomes login-only and renders only for signed-out visitors.

**Tech Stack:** React + react-bootstrap 2.10 (Bootstrap 5.3 color modes), FontAwesome (FA5 icon names), react-jhipster `Translate`/`translate`, Vitest + @testing-library/react, SCSS.

**Spec:** `docs/superpowers/specs/2026-11-27-settings-menu-design.md`

## Global Constraints

- Run npm only from the repo root (workspaces): tests via `npm run webapp:test --workspace gateway`.
- FontAwesome uses **FA5 icon names** in this repo (`sign-out-alt`, `circle-half-stroke` are existing examples). Use only: `cog`, `moon`, `sun`, `circle-half-stroke`, `sign-out-alt` (all FA5 free solid).
- Every UI string goes through an i18n key in `gateway/src/main/webapp/i18n/en/global.json` (en is the only locale). Existing keys to reuse: `global.menu.theme.main|light|dark|system`, `global.menu.account.logout`. New key: `global.menu.settings.main` = `"Settings"`.
- Follow the existing rail patterns: `NavDropdown` wrapper from `menu-components.tsx` (props: `icon: IconProp`, `name: string`, `id?`, `data-cy?`), `MenuItem` from `menu-item.tsx`.
- Theme state comes only from `useTheme()` in `app/shared/theme/theme.tsx` (`{ theme: 'light'|'dark'|'system'`, `setTheme(t) }`); do not touch the provider, the localStorage key (`portfolio-theme`), or the boot script.
- Commits go to the current feature branch (`feature/theme-toggle`); never push to `main`.
- Code must pass `npm run prettier:check`.

## Review Focus

1. **Unauthenticated visitor:** Settings shows the theme section but no Sign out; the Account menu (Sign in) still appears — pinned by Task 2's absence test and Task 3's header change.
2. **Keyboard users:** theme options are real `<button>`s with `aria-pressed` and `aria-label`, reachable by Tab — pinned by Task 1's aria assertions.
3. **Theme switch must not close the flyout:** options are plain buttons, not `DropdownItem`s, so react-bootstrap's `onSelect` never fires — manual check after Task 3 (click moon/sun, menu stays open).
4. **Persistence untouched:** picking a theme still writes `portfolio-theme` via the provider — already pinned by `app/shared/theme/theme.spec.tsx`; no new code may bypass `setTheme`.
5. **Flyout fit:** the segmented row must fit inside the `min-width: 12rem` flyout without wrapping — manual check after Task 1 (SCSS keeps the row one line).

---

### Task 1: `SettingsMenu` component with segmented theme switcher

**Files:**
- Create: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`
- Create: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx`
- Modify: `gateway/src/main/webapp/i18n/en/global.json` (add `menu.settings`)
- Modify: `gateway/src/main/webapp/app/shared/layout/header/header.scss` (theme section styles)

**Interfaces:**
- Consumes: `useTheme()` from `app/shared/theme/theme` → `{ theme: 'light'|'dark'|'system', setTheme: (t) => void }`; `NavDropdown` from `./menu-components`; `Translate, translate` from `react-jhipster`; `FontAwesomeIcon` from `@fortawesome/react-fontawesome`.
- Produces: `export const SettingsMenu = (props: { isAuthenticated?: boolean }) => JSX.Element` — Task 2 adds the logout item; Task 3 wires it into `header.tsx`.

- [ ] **Step 1: Write the failing test** — create `settings-menu.spec.tsx` mirroring the setup of `theme.spec.tsx` (render helper that clears the theme storage and wraps in `ThemeProvider`):

```tsx
import { fireEvent, render } from '@testing-library/react';
import { THEME_STORAGE_KEY, ThemeProvider } from 'app/shared/theme/theme';
import { SettingsMenu } from './settings-menu';

const renderSettingsMenu = (props = {}) => {
  window.localStorage.removeItem(THEME_STORAGE_KEY);
  return render(
    <ThemeProvider>
      <SettingsMenu {...props} />
    </ThemeProvider>
  );
};

describe('SettingsMenu', () => {
  afterEach(() => {
    document.documentElement.removeAttribute('data-bs-theme');
    window.localStorage.removeItem(THEME_STORAGE_KEY);
  });

  it('renders the settings rail item', () => {
    const { container } = renderSettingsMenu();
    expect(container.querySelector('[data-cy="settingsMenu"]')).not.toBeNull();
  });

  it('renders three theme options with the active one marked', () => {
    const { container } = renderSettingsMenu();
    const dark = container.querySelector('[data-cy="theme-dark"]');
    const light = container.querySelector('[data-cy="theme-light"]');
    const system = container.querySelector('[data-cy="theme-system"]');
    expect(dark).not.toBeNull();
    expect(light).not.toBeNull();
    expect(system).not.toBeNull();
    expect(dark.getAttribute('aria-pressed')).toBe('false');
    expect(light.getAttribute('aria-pressed')).toBe('false');
    expect(system.getAttribute('aria-pressed')).toBe('true'); // default theme is 'system'
  });

  it('clicking the dark option applies the dark theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-dark"]'));
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    expect(container.querySelector('[data-cy="theme-dark"]').getAttribute('aria-pressed')).toBe('true');
  });

  it('clicking the light option applies the light theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-light"]'));
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('light');
  });
});
```

(If `theme.spec.tsx` seeds or resets state differently, mirror its exact helper style; keep the four test names and assertions above.)

- [ ] **Step 2: Run the test to verify it fails**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL — `settings-menu.spec.tsx` cannot resolve `./settings-menu`.

- [ ] **Step 3: Add the i18n key** in `gateway/src/main/webapp/i18n/en/global.json`, inside the `"menu"` object next to `"theme"`:

```json
"settings": {
  "main": "Settings"
},
```

- [ ] **Step 4: Implement the component** in `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`. The markup below is fixed by the spec (segmented control, image order moon→sun→half, i.e. dark→light→system; plain `<button>`s so the flyout stays open on click):

```tsx
import React from 'react';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useTheme } from 'app/shared/theme/theme';

import { NavDropdown } from './menu-components';

const themeOptions = [
  { value: 'dark', icon: 'moon', key: 'global.menu.theme.dark' },
  { value: 'light', icon: 'sun', key: 'global.menu.theme.light' },
  { value: 'system', icon: 'circle-half-stroke', key: 'global.menu.theme.system' },
] as const;

export const SettingsMenu = (props: { isAuthenticated?: boolean }) => {
  const { theme, setTheme } = useTheme();

  return (
    <NavDropdown icon="cog" name={translate('global.menu.settings.main')} id="settings-menu" data-cy="settingsMenu">
      <div className="jh-theme-section">
        <span className="jh-theme-label">
          <Translate contentKey="global.menu.theme.main">Theme</Translate>
        </span>
        <div className="jh-theme-segment" role="group" aria-label={translate('global.menu.theme.main')}>
          {themeOptions.map(option => (
            <button
              key={option.value}
              type="button"
              data-cy={`theme-${option.value}`}
              className={theme === option.value ? 'active' : undefined}
              aria-pressed={theme === option.value}
              aria-label={translate(option.key)}
              onClick={() => setTheme(option.value)}
            >
              <FontAwesomeIcon icon={option.icon} />
            </button>
          ))}
        </div>
      </div>
    </NavDropdown>
  );
};
```

- [ ] **Step 5: Add the styles** to `gateway/src/main/webapp/app/shared/layout/header/header.scss`, after the existing `.dropdown-menu.jh-rail-flyout` block, using the file's existing variables:

```scss
.jh-theme-section {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.5rem 0.65rem;
}

.jh-theme-label {
  color: #c9cdd2;
  font-size: 0.9rem;
  white-space: nowrap;
}

.jh-theme-segment {
  display: inline-flex;
  align-items: center;
  border: 1px solid $flyout-border;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.04);
  overflow: hidden;

  button {
    display: inline-flex;
    align-items: center;
    padding: 0.3rem 0.6rem;
    border: 0;
    background: transparent;
    color: $rail-icon;

    svg {
      font-size: 0.9rem;
    }

    &:hover {
      color: #fff;
      background: $rail-hover-bg;
    }

    &.active {
      color: #fff;
      background: rgba(255, 255, 255, 0.14);
    }
  }
}
```

- [ ] **Step 6: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS — the 4 new tests pass; existing suite unaffected.

- [ ] **Step 7: Commit**

```bash
git add gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx gateway/src/main/webapp/i18n/en/global.json gateway/src/main/webapp/app/shared/layout/header/header.scss docs/superpowers
git commit -m "feat(theme): add settings menu with segmented theme switcher"
```

---

### Task 2: Sign out item in the Settings menu

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx`
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx`

**Interfaces:**
- Consumes: `SettingsMenu` from Task 1 (now takes `isAuthenticated?: boolean`); `MenuItem` from `./menu-item` (`{ children, icon: IconProp, to: string, id?, data-cy? }`); i18n key `global.menu.account.logout`.
- Produces: `SettingsMenu` with the logout entry (`data-cy="logout"`, links to `/logout`) rendered only when `isAuthenticated` — Task 3 relies on this.

- [ ] **Step 1: Write the failing tests** — add to the `describe` block in `settings-menu.spec.tsx`:

```tsx
  it('renders the sign out item when authenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true });
    expect(container.querySelector('[data-cy="logout"]')).not.toBeNull();
  });

  it('does not render the sign out item when unauthenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: false });
    expect(container.querySelector('[data-cy="logout"]')).toBeNull();
  });
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL — no `[data-cy="logout"]` element.

- [ ] **Step 3: Implement** — in `settings-menu.tsx`, import `MenuItem` from `./menu-item` and render after the theme section (the divider gives the groups the visual separation from the reference image):

```tsx
      <Dropdown.Divider />
      {props.isAuthenticated && (
        <MenuItem icon="sign-out-alt" to="/logout" data-cy="logout">
          <Translate contentKey="global.menu.account.logout">Sign out</Translate>
        </MenuItem>
      )}
```

(`Dropdown` is re-exported by react-bootstrap — import `{ Dropdown }` from `react-bootstrap` in `settings-menu.tsx`.)

- [ ] **Step 4: Run the tests to verify they pass**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS — the 6 tests pass.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/shared/layout/menus/settings-menu.tsx gateway/src/main/webapp/app/shared/layout/menus/settings-menu.spec.tsx
git commit -m "feat(theme): move sign out into the settings menu"
```

---

### Task 3: Wire into the header, simplify the Account menu, remove the old ThemeMenu

**Files:**
- Modify: `gateway/src/main/webapp/app/shared/layout/header/header.tsx` (import at top of file; `<ThemeMenu />` is at line 68)
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/account.tsx`
- Modify: `gateway/src/main/webapp/app/shared/layout/menus/index.ts` (barrel — only if it exports `ThemeMenu`)
- Delete: `gateway/src/main/webapp/app/shared/layout/menus/theme.tsx`
- Delete: `gateway/src/main/webapp/app/shared/layout/menus/theme.spec.tsx`

**Interfaces:**
- Consumes: `SettingsMenu` (`{ isAuthenticated?: boolean }`) from Task 2.
- Produces: final header rail order `Home → Entities → Admin → Locale → SettingsMenu → AccountMenu(only when unauthenticated)`.

- [ ] **Step 1: Update `header.tsx`** — replace the `ThemeMenu` import with `SettingsMenu` from `app/shared/layout/menus/settings-menu` (or the barrel, matching how the other menus are imported there), and replace the usage:

```tsx
<SettingsMenu isAuthenticated={props.isAuthenticated} />
{!props.isAuthenticated && <AccountMenu isAuthenticated={props.isAuthenticated} />}
```

- [ ] **Step 2: Simplify `account.tsx`** — it becomes sign-in-only: delete `accountMenuItemsAuthenticated` and the `isAuthenticated` conditional branches so `AccountMenu` always renders the login item (`id="login-item"`, `data-cy="login"`). Keep the `NavDropdown icon="user"` wrapper and the `id="account-menu"` / `data-cy="accountMenu"` attributes.

- [ ] **Step 3: Remove the old menu** — delete `menus/theme.tsx` and `menus/theme.spec.tsx`; if `menus/index.ts` re-exports `ThemeMenu`, replace that export with `SettingsMenu` from `./settings-menu`.

- [ ] **Step 4: Run the full gateway frontend suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS — no test references `ThemeMenu` anymore (any spec that did is updated in this task to reference `SettingsMenu`; `theme.spec.tsx` is deleted with its component; `app/shared/theme/theme.spec.tsx` and `header.spec.tsx` must still pass unchanged).

- [ ] **Step 5: Verify formatting**

Run: `npm run prettier:check`
Expected: PASS (run `npm run prettier:format` first if it fails on touched files).

- [ ] **Step 6: Commit**

```bash
git add -A gateway/src/main/webapp
git commit -m "refactor(layout): replace theme menu with settings menu in the sidebar rail"
```
