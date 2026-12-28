import { GATEWAY_MANIFEST_HREF, MFG_MANIFEST_HREF } from './manifests';

/**
 * Route-scoped PWA manifest selection: the first non-empty path segment decides the manifest.
 * Mirrors the inline `manifest-boot` script in `index.html` (first paint / offline document).
 */
export const manifestHrefForPath = (pathname: string): string => {
  const firstSegment = pathname.split('/').find(segment => segment !== '');
  return firstSegment === 'mfg' ? MFG_MANIFEST_HREF : GATEWAY_MANIFEST_HREF;
};
