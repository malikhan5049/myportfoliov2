import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { THEME_STORAGE_KEY, ThemeProvider, useTheme } from './theme';

type MediaQueryListEventListener = (event: MediaQueryListEvent) => void;

const listeners = new Set<MediaQueryListEventListener>();

let matchMediaMock: ReturnType<typeof vi.fn>;

const createMatchMedia = (matches: boolean) => (query: string) => ({
  matches,
  media: query,
  addEventListener: (_: string, callback: MediaQueryListEventListener) => listeners.add(callback),
  removeEventListener: (_: string, callback: MediaQueryListEventListener) => listeners.delete(callback),
});

const Probe = () => {
  const { theme, resolvedTheme, setTheme } = useTheme();
  return <button onClick={() => setTheme('dark')}>{`${theme}:${resolvedTheme}`}</button>;
};

const renderProbe = () =>
  render(
    <ThemeProvider>
      <Probe />
    </ThemeProvider>,
  );

describe('theme', () => {
  beforeEach(() => {
    localStorage.clear();
    listeners.clear();
    matchMediaMock = vi.fn().mockImplementation(createMatchMedia(false));
    vi.stubGlobal('matchMedia', matchMediaMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    document.documentElement.removeAttribute('data-bs-theme');
  });

  it('resolves system to light when matchMedia says light', () => {
    renderProbe();

    expect(screen.getByRole('button').textContent).toBe('system:light');
  });

  it('resolves system to dark when matchMedia says dark', () => {
    matchMediaMock.mockImplementation(createMatchMedia(true));

    renderProbe();

    expect(screen.getByRole('button').textContent).toBe('system:dark');
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
  });

  it('falls back to system for unknown stored values', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'banana');

    renderProbe();

    expect(screen.getByRole('button').textContent).toBe('system:light');
  });

  it('honors stored light/dark choices', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark');
    const darkRender = renderProbe();
    expect(darkRender.getByRole('button').textContent).toBe('dark:dark');
    darkRender.unmount();

    localStorage.clear();
    localStorage.setItem(THEME_STORAGE_KEY, 'light');
    const lightRender = renderProbe();
    expect(lightRender.getByRole('button').textContent).toBe('light:light');
  });

  it('setTheme persists and applies', () => {
    const { getByRole } = renderProbe();

    fireEvent.click(getByRole('button'));

    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    expect(getByRole('button').textContent).toBe('dark:dark');
  });

  it('follows OS change live while in system mode', () => {
    renderProbe();
    expect(screen.getByRole('button').textContent).toBe('system:light');

    act(() => {
      listeners.forEach(listener => listener({ matches: true } as MediaQueryListEvent));
    });

    expect(screen.getByRole('button').textContent).toBe('system:dark');
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
  });

  it('useTheme throws outside provider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});

    expect(() => render(<Probe />)).toThrow('useTheme must be used within a ThemeProvider');
  });

  it('falls back to system when localStorage access throws', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });

    const { getByRole } = renderProbe();
    expect(getByRole('button').textContent).toBe('system:light');

    fireEvent.click(getByRole('button'));
    expect(getByRole('button').textContent).toBe('dark:dark');
  });
});
