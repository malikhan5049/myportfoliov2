import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';

import { describe, expect, it } from 'vitest';

const webappDir = path.resolve(process.cwd(), 'src/main/webapp');
const indexPath = path.join(webappDir, 'index.html');
const globalJsonPath = path.join(webappDir, 'i18n/en/global.json');

if (!fs.existsSync(indexPath) || !fs.existsSync(globalJsonPath)) {
  throw new Error(`Could not find the webapp sources under ${webappDir}. Run the tests from the gateway workspace root.`);
}

const indexHtml = fs.readFileSync(indexPath, 'utf8');
const globalJson = JSON.parse(fs.readFileSync(globalJsonPath, 'utf8'));

const bootScriptMatch = indexHtml.match(/<title>Gateway<\/title>\s*<script>([\s\S]*?)<\/script>/);
const bootScript = bootScriptMatch ? bootScriptMatch[1] : '';

const bootTitle = (pathname: string, search?: string, historyState?: Record<string, unknown> | null): string => {
  const document = { title: 'Gateway' };
  const window: { location: { pathname: string; search?: string }; history?: { state: unknown } } = {
    location: { pathname, search },
  };
  if (historyState !== undefined) {
    window.history = { state: historyState };
  }
  vm.runInNewContext(bootScript, { window, document });
  return document.title;
};

const declaredServices = (): string[] => {
  const match = bootScript.match(/var services = \[([^\]]*)\]/);
  if (!match) {
    throw new Error('Could not locate the service segment list in the pre-boot title script');
  }
  return Array.from(match[1].matchAll(/'([^']+)'/g), service => service[1]);
};

describe('pre-boot document title', () => {
  it('declares an inline script directly after the static gateway title', () => {
    expect(bootScriptMatch).not.toBeNull();
  });

  it('uses exactly the service segments translated under global.service', () => {
    // `gateway` is a label for the collision-proof brand/title lookup, not a routed service segment.
    const i18nServices = Object.keys(globalJson.global.service)
      .filter(service => service !== 'gateway')
      .sort();
    expect(declaredServices().sort()).toEqual(i18nServices);
  });

  it.each([
    ['blog', 'Blog'],
    ['store', 'Store'],
    ['orders', 'Orders'],
    ['payments', 'Payments'],
  ])('derives the title for /%s as "%s"', (segment, expected) => {
    expect(bootTitle(`/${segment}`)).toBe(expected);
  });

  it('keeps the gateway title for non-service routes', () => {
    expect(bootTitle('/')).toBe('Gateway');
    expect(bootTitle('/dashboard')).toBe('Gateway');
  });

  it('keeps the API docs route scoped to the service in the query string', () => {
    expect(bootTitle('/admin/docs', '?service=blog')).toBe('Blog');
    expect(bootTitle('/admin/docs', '?service=store')).toBe('Store');
  });

  it('keeps the gateway title for API docs without a service query param', () => {
    expect(bootTitle('/admin/docs')).toBe('Gateway');
    expect(bootTitle('/admin/docs', '')).toBe('Gateway');
    expect(bootTitle('/admin/docs', '?service=nope')).toBe('Gateway');
    expect(bootTitle('/admin/docs', '?service=')).toBe('Gateway');
  });

  it('prefers the pathname service over the query param', () => {
    expect(bootTitle('/blog', '?service=store')).toBe('Blog');
  });

  it('keeps the gateway title on a gateway-origin tab reloaded on a remote route', () => {
    expect(bootTitle('/payments', '', { gatewayScope: true, idx: 3 })).toBe('Gateway');
    expect(bootTitle('/blog', '?service=store', { gatewayScope: true })).toBe('Gateway');
    expect(bootTitle('/admin/docs', '?service=blog', { gatewayScope: true })).toBe('Gateway');
  });

  it('keeps the service title on a direct-entry remote route with unrelated history state', () => {
    expect(bootTitle('/payments', '', null)).toBe('Payments');
    expect(bootTitle('/payments', '', { idx: 0 })).toBe('Payments');
    expect(bootTitle('/payments', '', { gatewayScope: false })).toBe('Payments');
  });
});
