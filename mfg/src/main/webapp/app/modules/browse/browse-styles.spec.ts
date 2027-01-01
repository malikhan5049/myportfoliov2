import { readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

type Declarations = Record<string, string>;
type Theme = 'light' | 'dark';

const browseStyles = readFileSync(path.join(import.meta.dirname, 'browse.scss'), 'utf8');
const appStyles = readFileSync(path.join(import.meta.dirname, '../../app.scss'), 'utf8');

const CHIP_SELECTOR = '.browse-active-filters__chip';
const REMOVE_SELECTOR = '.browse-active-filters__remove';
const SELECTED_ROW_SELECTOR = '.browse-facet-group__row--selected';
const DARK_SELECTED_ROW_SELECTOR = `[data-bs-theme='dark'] .browse-results ${SELECTED_ROW_SELECTOR}`;
const SELECTED_LABEL_SELECTOR = '.browse-facet-group__row--selected .browse-facet-group__label';
const SELECTED_COUNT_SELECTOR = '.browse-facet-group__row--selected .browse-facet-group__count';
const CHECKED_CHECKBOX_SELECTOR = '.browse-facet-group__row .form-check-input:checked';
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

/** The gateway shell defines only Bootstrap tokens, never mfg's --app-accent-* host tokens. */
const gatewayShellTokens = (theme: Theme): Declarations => ({ ...BOOTSTRAP_THEME_TOKENS[theme] });

const selectedRowRule = (theme: Theme): Declarations =>
  declarationsFor(browseStyles, theme === 'dark' ? DARK_SELECTED_ROW_SELECTOR : SELECTED_ROW_SELECTOR);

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

const remValue = (value: string): number => {
  const match = /^([0-9.]+)rem$/.exec(value.trim());
  const numeric = match?.[1];
  if (numeric === undefined) {
    throw new Error(`Expected a rem value, received ${value}`);
  }
  return Number.parseFloat(numeric);
};

const fontWeight = (value: string): number => {
  const numeric = Number.parseInt(value.trim(), 10);
  if (Number.isNaN(numeric)) {
    throw new Error(`Expected a numeric font-weight, received ${value}`);
  }
  return numeric;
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

  it('uses a bold chip face for prominence', () => {
    expect(fontWeight(declared(chip, 'font-weight'))).toBeGreaterThanOrEqual(600);
  });

  it.each(THEMES)('uses an accent surface distinct from the page in the %s theme', theme => {
    const tokens = themeTokens(theme);
    const background = resolveValue(declared(chip, 'background'), tokens);
    const page = resolveValue(declared(declarationsFor(appStyles, `[data-bs-theme='${theme}']`), '--app-surface'), tokens);

    expect(background).not.toBe(page);
    expect(contrastRatio(background, page), `${theme}: ${background} against ${page}`).toBeGreaterThanOrEqual(3);
  });

  it('gives the remove control a target of at least 24px and inherits the chip text colour', () => {
    const remove = declarationsFor(browseStyles, REMOVE_SELECTOR);

    expect(remValue(declared(remove, 'min-width'))).toBeGreaterThanOrEqual(1.5);
    expect(remValue(declared(remove, 'min-height'))).toBeGreaterThanOrEqual(1.5);
    expect(declared(remove, 'color')).toBe('inherit');
  });
});

describe('browse.scss selected facet rows', () => {
  it.each(THEMES)('gives selected rows an accent-tinted surface with legible label text in the %s theme', theme => {
    const tokens = themeTokens(theme);
    const row = selectedRowRule(theme);
    const background = resolveValue(declared(row, 'background'), tokens);
    const color = resolveValue(declared(row, 'color'), tokens);
    const base = declarationsFor(browseStyles, SELECTED_ROW_SELECTOR);
    const label = declarationsFor(browseStyles, SELECTED_LABEL_SELECTOR);

    expect(contrastRatio(color, background), `${theme}: ${color} on ${background}`).toBeGreaterThanOrEqual(MIN_CONTRAST_RATIO);
    expect(declared(base, 'border-inline-start')).toContain('var(--app-accent-solid');
    expect(fontWeight(declared(label, 'font-weight'))).toBeGreaterThanOrEqual(600);
    expect(declared(label, 'color')).toBe('inherit');
  });

  it.each(THEMES)('keeps selected rows readable in the gateway shell without host --app-accent-soft in the %s theme', theme => {
    const tokens = gatewayShellTokens(theme);
    expect(tokens['--app-accent-soft']).toBeUndefined();
    const row = selectedRowRule(theme);
    const background = resolveValue(declared(row, 'background'), tokens);
    const color = resolveValue(declared(row, 'color'), tokens);

    expect(contrastRatio(color, background), `${theme}: ${color} on ${background}`).toBeGreaterThanOrEqual(MIN_CONTRAST_RATIO);
  });

  it('falls back to a dark purple surface with light text in the dark theme so white-on-lavender cannot recur', () => {
    const tokens = gatewayShellTokens('dark');
    const row = selectedRowRule('dark');
    const background = resolveValue(declared(row, 'background'), tokens);
    const color = resolveValue(declared(row, 'color'), tokens);

    expect(contrastRatio(background, '#ffffff'), `dark selected background ${background}`).toBeGreaterThanOrEqual(7);
    expect(contrastRatio(color, background), `dark: ${color} on ${background}`).toBeGreaterThanOrEqual(MIN_CONTRAST_RATIO);
  });

  it('restricts the generic row hover to unselected rows and leaves the selected hover surface alone', () => {
    const hover = declarationsFor(browseStyles, '.browse-facet-group__row:not(.browse-facet-group__row--selected):hover');
    expect(declared(hover, 'background')).toContain('var(--app-surface-hover');

    const selectedHover = declarationsFor(browseStyles, '.browse-facet-group__row--selected:hover');
    expect(selectedHover['background']).toBeUndefined();
    expect(declared(selectedHover, 'border-inline-start-color')).toContain('var(--app-accent-solid-hover');
  });

  it.each(THEMES)('keeps the selected row count badge legible in the %s theme', theme => {
    const tokens = themeTokens(theme);
    const count = declarationsFor(browseStyles, SELECTED_COUNT_SELECTOR);
    const background = resolveValue(declared(count, 'background'), tokens);
    const color = resolveValue(declared(count, 'color'), tokens);

    expect(contrastRatio(color, background), `${theme}: ${color} on ${background}`).toBeGreaterThanOrEqual(MIN_CONTRAST_RATIO);
  });

  it('fills checked facet checkboxes with the accent colour', () => {
    const checked = declarationsFor(browseStyles, CHECKED_CHECKBOX_SELECTOR);

    expect(declared(checked, 'background-color')).toContain('var(--app-accent-solid');
    expect(declared(checked, 'border-color')).toContain('var(--app-accent-solid');
  });
});
