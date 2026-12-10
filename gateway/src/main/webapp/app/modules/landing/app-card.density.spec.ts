import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

// jsdom never applies SCSS, so the source is read directly — the same convention as `app-card.spec.tsx`.
// The candidate list keeps the spec working whether Vitest is launched from the app or from the repo root.
const candidates = [
  'app/modules/landing/app-card.scss',
  'src/main/webapp/app/modules/landing/app-card.scss',
  'gateway/src/main/webapp/app/modules/landing/app-card.scss',
];
const cardStyles = (() => {
  const filePath = candidates.map(candidate => path.resolve(process.cwd(), candidate)).find(existsSync);
  if (!filePath) {
    throw new Error(`app-card.scss not found from ${process.cwd()}`);
  }
  return readFileSync(filePath, 'utf8');
})();

describe('AppCard compact density styles', () => {
  it('keeps the overflow chip out of the comfortable layout', () => {
    // Comfortable already shows every tag, so the chip only ever appears behind `.landing--compact`.
    expect(cardStyles).toMatch(/\.app-card-tag--more\s*\{[^}]*display:\s*none/);
  });

  it('hides the meta line and fixes the cover height in compact', () => {
    expect(cardStyles).toMatch(/\.landing--compact \.app-card-meta\s*\{[^}]*display:\s*none/);
    expect(cardStyles).toMatch(/\.landing--compact \.app-card-cover\s*\{[^}]*height:\s*4\.75rem/);
  });

  it('collapses the third tag onward and reveals the overflow chip in compact', () => {
    // Rendered order is tags 1..n followed by the chip, so for three tags the chip is child 4 and for
    // four tags child 5 — always inside `nth-child(n + 3)`'s range. The cap must exclude the chip, or
    // its higher specificity beats the reveal rule and no chip ever shows.
    const capRule = cardStyles.match(/\.landing--compact \.app-card-tags \.app-card-tag:nth-child\(n \+ 3\)[^{]*\{[^}]*\}/)?.[0] ?? '';

    expect(capRule).not.toBe('');
    expect(capRule).toContain(':not(.app-card-tag--more)');
    expect(capRule).toMatch(/display:\s*none/);
    expect(cardStyles).toMatch(/\.landing--compact \.app-card-tag--more\s*\{[^}]*display:\s*inline-flex/);
  });

  it('lets the header wrap at either density so the actions group is never clipped away', () => {
    // `.app-card` clips overflow instead of scrolling, so a header row that is wider than the card
    // silently drops the kebab off the right edge. The protection sits on the base rules because the
    // comfortable row over-subscribes too: the status pill lives in the header and two-up cards at `md`
    // are only ~330px wide.
    expect(cardStyles).toMatch(/\.app-card-header\s*\{[^}]*flex-wrap:\s*wrap/);
    // Without a non-shrinking basis the actions group is squeezed to zero before the header wraps.
    expect(cardStyles).toMatch(/\.app-card-actions\s*\{[^}]*flex:\s*0 0 auto/);
    // The pill is short text; left to wrap it would split "Not running" across two lines.
    expect(cardStyles).toMatch(/\.app-card-status\s*\{[^}]*white-space:\s*nowrap/);

    // Declared exactly once: a compact-scoped duplicate could silently drift from the base rule.
    expect(cardStyles).not.toMatch(/\.landing--compact \.app-card-header\s*\{[^}]*flex-wrap/);
    expect(cardStyles).not.toMatch(/\.landing--compact \.app-card-actions\s*\{/);
    expect(cardStyles).not.toMatch(/\.landing--compact \.app-card-status\s*\{/);
  });
});
