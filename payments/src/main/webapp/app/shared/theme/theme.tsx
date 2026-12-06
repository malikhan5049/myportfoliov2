import React, { createContext, use, useCallback, useEffect, useMemo, useState } from 'react';

export type Theme = 'light' | 'dark' | 'system';
export type ResolvedTheme = 'light' | 'dark';

export const THEME_COOKIE_NAME = 'portfolio-theme';

export interface IThemeContextValue {
  theme: Theme;
  resolvedTheme: ResolvedTheme;
  setTheme: (theme: Theme) => void;
}

const isTheme = (value: unknown): value is Theme => value === 'light' || value === 'dark' || value === 'system';

const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)';

const COOKIE_ATTRIBUTES = 'Path=/; Max-Age=31536000; SameSite=Lax';

const readThemeCookie = (): string | null => {
  const match = document.cookie.match(new RegExp(`(?:^|; )${THEME_COOKIE_NAME}=([^;]*)`));
  return match ? match[1] : null;
};

const writeThemeCookie = (value: Theme): void => {
  document.cookie = `${THEME_COOKIE_NAME}=${value}; ${COOKIE_ATTRIBUTES}`;
};

const readStoredTheme = (): Theme => {
  try {
    const stored = readThemeCookie();
    return isTheme(stored) ? stored : 'system';
  } catch {
    return 'system';
  }
};

const resolveTheme = (theme: Theme): ResolvedTheme => {
  if (theme !== 'system') {
    return theme;
  }
  return window.matchMedia(DARK_MEDIA_QUERY).matches ? 'dark' : 'light';
};

const ThemeContext = createContext<IThemeContextValue | undefined>(undefined);

export const ThemeProvider = ({ children }: { children: React.ReactNode }) => {
  const [theme, setThemeState] = useState<Theme>(readStoredTheme);
  const [resolvedTheme, setResolvedTheme] = useState<ResolvedTheme>(() => resolveTheme(theme));

  useEffect(() => {
    const mediaQuery = window.matchMedia(DARK_MEDIA_QUERY);
    const resolved = theme === 'system' ? (mediaQuery.matches ? 'dark' : 'light') : theme;
    setResolvedTheme(resolved);
    document.documentElement.setAttribute('data-bs-theme', resolved);

    if (theme !== 'system') {
      return undefined;
    }

    const handleChange = (event: MediaQueryListEvent) => {
      const next: ResolvedTheme = event.matches ? 'dark' : 'light';
      setResolvedTheme(next);
      document.documentElement.setAttribute('data-bs-theme', next);
    };

    mediaQuery.addEventListener('change', handleChange);
    return () => mediaQuery.removeEventListener('change', handleChange);
  }, [theme]);

  const setTheme = useCallback((nextTheme: Theme) => {
    if (!isTheme(nextTheme)) {
      return;
    }
    try {
      writeThemeCookie(nextTheme);
    } catch {
      // storage can be unavailable (private mode, blocked cookies); the in-memory theme still applies
    }
    setThemeState(nextTheme);
  }, []);

  const value = useMemo<IThemeContextValue>(() => ({ theme, resolvedTheme, setTheme }), [theme, resolvedTheme, setTheme]);

  return <ThemeContext value={value}>{children}</ThemeContext>;
};

export const useTheme = (): IThemeContextValue => {
  const context = use(ThemeContext);
  if (context === undefined) {
    throw new Error('useTheme must be used within a ThemeProvider');
  }
  return context;
};
