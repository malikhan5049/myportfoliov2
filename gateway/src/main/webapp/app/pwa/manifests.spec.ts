import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { GATEWAY_MANIFEST, GATEWAY_MANIFEST_HREF, MFG_MANIFEST, MFG_MANIFEST_HREF } from './manifests';

const ICONS = [
  { size: '192x192', src: '/content/images/my-app-store-icon-192.png' },
  { size: '256x256', src: '/content/images/my-app-store-icon-256.png' },
  { size: '384x384', src: '/content/images/my-app-store-icon-384.png' },
  { size: '512x512', src: '/content/images/my-app-store-icon-512.png' },
];

describe('route manifest definitions', () => {
  it('exposes the manifest hrefs', () => {
    expect(GATEWAY_MANIFEST_HREF).toBe('/manifest.webmanifest');
    expect(MFG_MANIFEST_HREF).toBe('/mfg/manifest.webmanifest');
  });

  it('defines the gateway manifest scoped to /', () => {
    expect(GATEWAY_MANIFEST).toMatchObject({
      id: '/',
      name: 'My Portfolio',
      short_name: 'My Portfolio',
      start_url: '/',
      scope: '/',
      display: 'standalone',
      theme_color: '#000000',
      background_color: '#e0e0e0',
    });
    expect(GATEWAY_MANIFEST.icons).toEqual(ICONS.map(icon => ({ src: icon.src, sizes: icon.size, type: 'image/png' })));
  });

  it('defines the mfg manifest scoped to /mfg', () => {
    expect(MFG_MANIFEST).toMatchObject({
      id: '/mfg',
      name: 'Mfg',
      short_name: 'Mfg',
      start_url: '/mfg',
      scope: '/mfg',
      display: 'standalone',
      orientation: 'portrait',
      theme_color: '#000000',
      background_color: '#e0e0e0',
    });
    expect(MFG_MANIFEST.icons).toEqual(ICONS.map(icon => ({ src: icon.src, sizes: icon.size, type: 'image/png' })));
  });

  it('mirrors mfg/src/main/webapp/manifest.webapp metadata', () => {
    const source = JSON.parse(readFileSync(resolve(process.cwd(), '../mfg/src/main/webapp/manifest.webapp'), 'utf8')) as {
      name: string;
      short_name: string;
      theme_color: string;
      background_color: string;
      display: string;
      orientation: string;
      icons: { src: string; sizes: string; type: string }[];
    };
    expect(MFG_MANIFEST.name).toBe(source.name);
    expect(MFG_MANIFEST.short_name).toBe(source.short_name);
    expect(MFG_MANIFEST.theme_color).toBe(source.theme_color);
    expect(MFG_MANIFEST.background_color).toBe(source.background_color);
    expect(MFG_MANIFEST.display).toBe(source.display);
    expect(MFG_MANIFEST.orientation).toBe(source.orientation);
    expect(MFG_MANIFEST.icons).toEqual(
      source.icons.map(icon => ({
        src: icon.src.replace(/^\.\/(?=content\/)/, '/'),
        sizes: icon.sizes,
        type: icon.type,
      })),
    );
  });
});
