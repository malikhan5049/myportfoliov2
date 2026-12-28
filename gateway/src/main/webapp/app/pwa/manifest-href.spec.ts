import { describe, expect, it } from 'vitest';

import { GATEWAY_MANIFEST_HREF, MFG_MANIFEST_HREF } from './manifests';
import { manifestHrefForPath } from './manifest-href';

describe('manifestHrefForPath', () => {
  it.each([
    ['/', GATEWAY_MANIFEST_HREF],
    ['/mfg', MFG_MANIFEST_HREF],
    ['/mfg/', MFG_MANIFEST_HREF],
    ['/mfg/plan', MFG_MANIFEST_HREF],
    ['/mfg/browse', MFG_MANIFEST_HREF],
    ['/mfg-extra', GATEWAY_MANIFEST_HREF],
    ['/blog', GATEWAY_MANIFEST_HREF],
    ['/settings', GATEWAY_MANIFEST_HREF],
  ])('selects the manifest for %s', (pathname, expected) => {
    expect(manifestHrefForPath(pathname)).toBe(expected);
  });
});
