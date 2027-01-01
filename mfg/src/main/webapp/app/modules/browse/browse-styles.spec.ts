import { readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

type Declarations = Record<string, string>;
type Theme = 'light' | 'dark';

const browseStyles = readFileSync(path.join(import.meta.dirname, 'browse.scss'), 'utf8');
const appStyles = readFileSync(path.join(import.meta.dirname, '../../app.scss'), 'utf8');

const CHIP_SELECTOR = '.browse-active-filters__chip';
const THEMES: readonly Theme[] = ['light', 'dark'];
const MIN_CONTRAST_RATIO = 4.5;

/**
 * Bootstrap 5.3.8 neutral theme tokens (`_variables.scss` and `_variables-dark.scss`) that the
 * chip rule may resolve through. Only tokens whose light and dark values differ are listed.
 */
const BOOTSTRAP_THEME_TOKENS: Record<Theme, Declarations> = {
  light: {
    '--bs-body-bg': '#ffffff',
    '--bs-body-color': '#212529',
    '--bs-emphasis-color': '#000000',
    '--bs-secondary-bg': '#e9ecef',
    '--bs-tertiary-bg': '#f8f9fa',
  },
  dark: {
    '--bs-body-bg': '#212529',
    '--bs-body-color': '#dee2e6',
    '--bs-emphasis-color': '#ffffff',
    '--bs-secondary-bg': '#343a40',
    '--bs-tertiary-bg': '#2b3035',
  },
};

const declarationsFor = (css: string, selector: string): Declarations => {
  const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const match = new RegExp(`${escaped}\\s*\\{([^}]*)\\}`).exec(css);
  const body = match?.[1];
  if (body === undefined) {
    throw new Error(`Expected a flat CSS rule for ${selector}`);
  }
  const declarations: Declarations = {};
  for (const entry of body.split(';')) {
    const separator = entry.indexOf(':');
    if (separator === -1) {
      continue;
    }
    declarations[entry.slice(0, separator).trim()] = entry.slice(separator + 1).trim();
  }
  return declarations;
};

const declared = (declarations: Declarations, property: string): string => {
  const value = declarations[property];
  if (value === undefined) {
    throw new Error(`Expected declaration ${property}`);
  }
  return value;
};

const themeTokens = (theme: Theme): Declarations => ({
  ...BOOTSTRAP_THEME_TOKENS[theme],
  ...declarationsFor(appStyles, `[data-bs-theme='${theme}']`),
});

const resolveValue = (value: string, tokens: Declarations): string => {
  const match = /^var\(\s*(--[a-z0-9-]+)\s*(?:,\s*(.+))?\)$/i.exec(value.trim());
  if (!match) {
    return value.trim();
  }
  const customProperty = match[1];
  const fallback = match[2];
  const themed = customProperty !== undefined ? tokens[customProperty] : undefined;
  if (themed !== undefined) {
    return resolveValue(themed, tokens);
  }
  if (fallback !== undefined) {
    return resolveValue(fallback, tokens);
  }
  throw new Error(`Unresolvable CSS custom property ${value}`);
};

const rgb = (color: string): { red: number; green: number; blue: number } => {
  const match = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(color.trim());
  const digits = match?.[1];
  if (digits === undefined) {
    throw new Error(`Expected a hex colour, received ${color}`);
  }
  const expanded = digits.length === 3 ? [...digits].map(digit => digit + digit).join('') : digits;
  return {
    red: Number.parseInt(expanded.slice(0, 2), 16),
    green: Number.parseInt(expanded.slice(2, 4), 16),
    blue: Number.parseInt(expanded.slice(4, 6), 16),
  };
};

const linear = (channel: number): number => {
  const normalized = channel / 255;
  return normalized <= 0.03928 ? normalized / 12.92 : ((normalized + 0.055) / 1.055) ** 2.4;
};

const luminance = (color: string): number => {
  const { red, green, blue } = rgb(color);
  return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue);
};

const contrastRatio = (foreground: string, background: string): number => {
  const lighter = Math.max(luminance(foreground), luminance(background));
  const darker = Math.min(luminance(foreground), luminance(background));
  return (lighter + 0.05) / (darker + 0.05);
};

describe('browse.scss active filter chips', () => {
  const chip = declarationsFor(browseStyles, CHIP_SELECTOR);

  const resolvedChip = (theme: Theme) => {
    const tokens = themeTokens(theme);
    return {
      tokens,
      background: resolveValue(declared(chip, 'background'), tokens),
      color: resolveValue(declared(chip, 'color'), tokens),
    };
  };

  it.each(THEMES)('keeps chip text legible on its pill background in the %s theme', theme => {
    const { background, color } = resolvedChip(theme);

    expect(contrastRatio(color, background), `${theme}: ${color} on ${background}`).toBeGreaterThanOrEqual(MIN_CONTRAST_RATIO);
  });

  it('sets --bs-badge-color to the same theme-aware colour so Bootstrap .badge cannot force white text', () => {
    const badgeColor = declared(chip, '--bs-badge-color');

    for (const theme of THEMES) {
      const { tokens, background, color } = resolvedChip(theme);
      const resolvedBadgeColor = resolveValue(badgeColor, tokens);

      expect(resolvedBadgeColor).toBe(color);
      expect(contrastRatio(resolvedBadgeColor, background), `${theme}: ${resolvedBadgeColor} on ${background}`).toBeGreaterThanOrEqual(
        MIN_CONTRAST_RATIO,
      );
    }
  });
});
