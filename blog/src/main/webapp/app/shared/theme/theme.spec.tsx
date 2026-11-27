import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { THEME_COOKIE_NAME, ThemeProvider, useTheme } from './theme';

type MediaQueryListEventListener = (event: MediaQueryListEvent) => void;

const setThemeCookie = (value: string) => {
  document.cookie = `${THEME_COOKIE_NAME}=${value}; Path=/`;
};

const clearThemeCookie = () => {
  document.cookie = `${THEME_COOKIE_NAME}=; Max-Age=0; Path=/`;
};

type CookieOverrides = { get?: () => string; set?: (value: string) => void };

// happy-dom exposes `cookie` through the document's prototype chain, so the accessor is not always
// reachable from `Object.getOwnPropertyDescriptor(document, ...)` or the immediate prototype.
const findCookieDescriptor = (): PropertyDescriptor | undefined => {
  let target: object | null = document;
  while (target) {
    const descriptor = Object.getOwnPropertyDescriptor(target, 'cookie');
    if (descriptor) {
      return descriptor;
    }
    target = Object.getPrototypeOf(target) as object | null;
  }
  return undefined;
};

// Override the accessor on the instance and hand back a restore fn. Installing on the instance is
// what makes the override effective (spying on the prototype is bypassed); restore deletes the own
// property so the original chain takes over again.
const overrideCookie = (overrides: CookieOverrides): (() => void) => {
  const ownDescriptor = Object.getOwnPropertyDescriptor(document, 'cookie');
  const original = findCookieDescriptor();

  let originalGet: (() => string) | undefined;
  let originalSet: ((value: string) => void) | undefined;
  if (original && original.get) {
    const get = original.get;
    originalGet = () => get.call(document) as string;
  }
  if (original && original.set) {
    const set = original.set;
    originalSet = (value: string) => set.call(document, value);
  }

  let stored = '';
  Object.defineProperty(document, 'cookie', {
    configurable: true,
    get: overrides.get ?? originalGet ?? (() => stored),
    set:
      overrides.set ??
      originalSet ??
      ((value: string) => {
        stored = value;
      }),
  });

  return () => {
    if (ownDescriptor) {
      Object.defineProperty(document, 'cookie', ownDescriptor);
    } else if (!Reflect.deleteProperty(document, 'cookie') && original) {
      Object.defineProperty(document, 'cookie', original);
    }
  };
};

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
    clearThemeCookie();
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
    setThemeCookie('banana');

    renderProbe();

    expect(screen.getByRole('button').textContent).toBe('system:light');
  });

  it('honors stored light/dark choices', () => {
    setThemeCookie('dark');
    const darkRender = renderProbe();
    expect(darkRender.getByRole('button').textContent).toBe('dark:dark');
    darkRender.unmount();

    setThemeCookie('light');
    const lightRender = renderProbe();
    expect(lightRender.getByRole('button').textContent).toBe('light:light');
  });

  it('setTheme persists and applies', () => {
    const { getByRole } = renderProbe();

    fireEvent.click(getByRole('button'));

    expect(document.cookie).toContain(`${THEME_COOKIE_NAME}=dark`);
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

  it('setTheme still applies when cookie write throws', () => {
    const restoreCookie = overrideCookie({
      set() {
        throw new Error('blocked');
      },
    });

    try {
      const { getByRole } = renderProbe();

      fireEvent.click(getByRole('button'));

      expect(getByRole('button').textContent).toBe('dark:dark');
      expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    } finally {
      restoreCookie();
    }
  });

  it('falls back to system when the cookie cannot be read', () => {
    const restoreCookie = overrideCookie({
      get(): string {
        throw new Error('blocked');
      },
    });

    try {
      renderProbe();

      expect(screen.getByRole('button').textContent).toBe('system:light');
    } finally {
      restoreCookie();
    }
  });

  it('useTheme throws outside provider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});

    expect(() => render(<Probe />)).toThrow('useTheme must be used within a ThemeProvider');
  });
});
