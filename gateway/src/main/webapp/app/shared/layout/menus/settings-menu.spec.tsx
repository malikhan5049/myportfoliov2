import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { TranslatorContext } from 'react-jhipster';

import { fireEvent, render } from '@testing-library/react';
import { MemoryRouter } from 'react-router';

import { registerTranslations } from 'app/shared/reducers/locale';
import { THEME_COOKIE_NAME, ThemeProvider } from 'app/shared/theme/theme';

import { SettingsMenu } from './settings-menu';

const clearThemeCookie = () => {
  document.cookie = `${THEME_COOKIE_NAME}=; Max-Age=0; Path=/`;
};

const renderSettingsMenu = (props = {}) => {
  clearThemeCookie();
  return render(
    <MemoryRouter>
      <ThemeProvider>
        <SettingsMenu {...props} />
      </ThemeProvider>
    </MemoryRouter>,
  );
};

describe('SettingsMenu', () => {
  beforeAll(async () => {
    TranslatorContext.setDefaultLocale('en');
    await registerTranslations('en');
  });

  beforeEach(() => {
    vi.stubGlobal(
      'matchMedia',
      vi.fn().mockImplementation((query: string) => ({
        matches: false,
        media: query,
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      })),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    document.documentElement.removeAttribute('data-bs-theme');
    clearThemeCookie();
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
    expect(dark!.getAttribute('aria-pressed')).toBe('false');
    expect(light!.getAttribute('aria-pressed')).toBe('false');
    expect(system!.getAttribute('aria-pressed')).toBe('true'); // default theme is 'system'
  });

  it('clicking the dark option applies the dark theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-dark"]')!);
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    expect(container.querySelector('[data-cy="theme-dark"]')!.getAttribute('aria-pressed')).toBe('true');
  });

  it('clicking the light option applies the light theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-light"]')!);
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('light');
  });

  it('renders the sign out item when authenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true });
    expect(container.querySelector('[data-cy="logout"]')).not.toBeNull();
  });

  it('does not render the sign out item when unauthenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: false });
    expect(container.querySelector('[data-cy="logout"]')).toBeNull();
  });
});
