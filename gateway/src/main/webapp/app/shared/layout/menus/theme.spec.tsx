import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter } from 'react-router';

import { fireEvent, render, screen } from '@testing-library/react';
import { Provider } from 'react-redux';

import initStore from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';
import { THEME_COOKIE_NAME, ThemeProvider } from 'app/shared/theme/theme';

import { ThemeMenu } from './theme';

const renderThemeMenu = () =>
  render(
    <Provider store={initStore()}>
      <MemoryRouter>
        <ThemeProvider>
          <ThemeMenu />
        </ThemeProvider>
      </MemoryRouter>
    </Provider>,
  );

describe('ThemeMenu', () => {
  beforeAll(async () => {
    TranslatorContext.setDefaultLocale('en');
    await registerTranslations('en');
  });

  beforeEach(() => {
    document.cookie = `${THEME_COOKIE_NAME}=; Max-Age=0; Path=/`;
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
  });

  it('renders a theme toggle', () => {
    renderThemeMenu();

    expect(screen.getByLabelText('Theme')).toBeTruthy();
  });

  it('marks the active theme', () => {
    renderThemeMenu();

    fireEvent.click(screen.getByLabelText('Theme'));

    const activeItem = screen.getByText('System').closest('.dropdown-item');
    expect(activeItem?.classList.contains('active')).toBe(true);
    expect(screen.getByText('Light').closest('.dropdown-item')?.classList.contains('active')).toBe(false);
  });

  it('clicking Dark sets theme', () => {
    renderThemeMenu();

    fireEvent.click(screen.getByLabelText('Theme'));
    fireEvent.click(screen.getByText('Dark'));

    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    expect(document.cookie).toContain(`${THEME_COOKIE_NAME}=dark`);
  });
});
