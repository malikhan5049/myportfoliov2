import { describe, expect, it } from 'vitest';
import { resolveRouteManifest } from '../../../../pwa/route-manifests-plugin';
import { GATEWAY_MANIFEST, MFG_MANIFEST } from '../../../main/webapp/app/pwa/manifests';

describe('resolveRouteManifest', () => {
  it('maps the gateway manifest path', () => {
    expect(resolveRouteManifest('/manifest.webmanifest')).toEqual({
      href: '/manifest.webmanifest',
      fileName: 'manifest.webmanifest',
      manifest: GATEWAY_MANIFEST,
    });
  });

  it('maps the mfg manifest path', () => {
    expect(resolveRouteManifest('/mfg/manifest.webmanifest')).toEqual({
      href: '/mfg/manifest.webmanifest',
      fileName: 'mfg/manifest.webmanifest',
      manifest: MFG_MANIFEST,
    });
  });

  it('ignores document routes and unknown paths', () => {
    expect(resolveRouteManifest('/mfg')).toBeNull();
    expect(resolveRouteManifest('/')).toBeNull();
    expect(resolveRouteManifest('/other')).toBeNull();
  });
});
