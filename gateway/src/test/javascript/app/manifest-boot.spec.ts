import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { Window } from 'happy-dom';
import { describe, expect, it } from 'vitest';

const html = readFileSync(resolve(process.cwd(), 'src/main/webapp/index.html'), 'utf8');
const scriptMatch = html.match(/<script id="manifest-boot">([\s\S]*?)<\/script>/);
const script = scriptMatch?.[1] ?? '';

function manifestHrefAfterBoot(pathname: string): string | null {
  const window = new Window({ url: `http://localhost:9000${pathname}` });
  window.document.head.innerHTML =
    '<link rel="manifest" href="/manifest.webmanifest" /><script id="manifest-boot">' + script + '</script>';
  window.eval(script);
  return window.document.head.querySelector('link[rel="manifest"]')?.getAttribute('href') ?? null;
}

describe('manifest boot script', () => {
  it('is present in index.html with the default link', () => {
    expect(script).not.toBe('');
    expect(html).toContain('<link rel="manifest" href="/manifest.webmanifest" />');
  });

  it.each([
    ['/', '/manifest.webmanifest'],
    ['/mfg', '/mfg/manifest.webmanifest'],
    ['/mfg/', '/mfg/manifest.webmanifest'],
    ['/mfg/plan', '/mfg/manifest.webmanifest'],
    ['/mfg/browse', '/mfg/manifest.webmanifest'],
    ['/mfg/calendar?tab=1', '/mfg/manifest.webmanifest'],
    ['/mfg-extra', '/manifest.webmanifest'],
    ['/blog', '/manifest.webmanifest'],
    ['/settings#theme', '/manifest.webmanifest'],
  ])('selects the manifest for %s', (pathname, expected) => {
    expect(manifestHrefAfterBoot(pathname)).toBe(expected);
  });
});
