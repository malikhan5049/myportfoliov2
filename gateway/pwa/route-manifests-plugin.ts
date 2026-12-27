import type { Plugin } from 'vite';

import {
  GATEWAY_MANIFEST,
  GATEWAY_MANIFEST_HREF,
  MFG_MANIFEST,
  MFG_MANIFEST_HREF,
  type WebAppManifest,
} from '../src/main/webapp/app/pwa/manifests';

export type RouteManifestAsset = {
  href: string;
  fileName: string;
  manifest: WebAppManifest;
};

const ROUTE_MANIFESTS: Record<string, RouteManifestAsset> = {
  [GATEWAY_MANIFEST_HREF]: {
    href: GATEWAY_MANIFEST_HREF,
    fileName: 'manifest.webmanifest',
    manifest: GATEWAY_MANIFEST,
  },
  [MFG_MANIFEST_HREF]: {
    href: MFG_MANIFEST_HREF,
    fileName: 'mfg/manifest.webmanifest',
    manifest: MFG_MANIFEST,
  },
};

export function resolveRouteManifest(pathname: string): RouteManifestAsset | null {
  if (!Object.prototype.hasOwnProperty.call(ROUTE_MANIFESTS, pathname)) {
    return null;
  }
  return ROUTE_MANIFESTS[pathname];
}

export function routeManifestsPlugin(): Plugin {
  return {
    name: 'route-manifests',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const pathname = new URL(req.url ?? '/', 'http://localhost').pathname;
        const asset = resolveRouteManifest(pathname);
        if (!asset) {
          next();
          return;
        }
        res.statusCode = 200;
        res.setHeader('Content-Type', 'application/manifest+json');
        res.end(JSON.stringify(asset.manifest));
      });
    },
    generateBundle() {
      const asset = resolveRouteManifest(MFG_MANIFEST_HREF);
      if (!asset) {
        return;
      }
      this.emitFile({
        type: 'asset',
        fileName: asset.fileName,
        source: `${JSON.stringify(asset.manifest, null, 2)}\n`,
      });
    },
  };
}

export default routeManifestsPlugin;
