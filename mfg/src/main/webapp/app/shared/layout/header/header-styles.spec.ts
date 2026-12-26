import { readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

const headerStyles = readFileSync(path.join(import.meta.dirname, 'header.scss'), 'utf8');

describe('header.scss theme switcher styles', () => {
  it.each(['.jh-theme-section', '.jh-theme-label', '.jh-theme-segment'])('defines %s locally', selector => {
    expect(headerStyles).toContain(selector);
  });

  it('styles the active segment button state', () => {
    expect(headerStyles).toMatch(/\.jh-theme-segment\s*\{[\s\S]*&\.active\s*\{/);
  });
});
