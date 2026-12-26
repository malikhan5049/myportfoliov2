import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';

const entry = readFileSync(join(import.meta.dirname, 'plan.tsx'), 'utf8');
const styles = readFileSync(join(import.meta.dirname, 'plan.scss'), 'utf8');

describe('plan stylesheet wiring', () => {
  it('imports the plan stylesheet from the module entry', () => {
    expect(entry).toContain("import './plan.scss';");
  });

  it.each([
    '.plan-page',
    '.plan-summary-grid',
    '.plan-stat',
    '.plan-panel',
    '.plan-events',
    '.plan-commitment',
    '.plan-item',
    '.plan-badge',
    '.plan-empty',
    '.plan-callout',
  ])('defines %s', selector => {
    expect(styles).toContain(selector);
  });

  it('clears the legacy fixed top navbar', () => {
    expect(styles).toContain('.jh-navbar.fixed-top');
  });

  it('includes responsive, hover and reduced-motion guards', () => {
    expect(styles).toContain('max-width: 576px');
    expect(styles).toContain('@media (hover: hover)');
    expect(styles).toContain('@media (prefers-reduced-motion: reduce)');
  });
});
