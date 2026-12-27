export const GATEWAY_MANIFEST_HREF = '/manifest.webmanifest';
export const MFG_MANIFEST_HREF = '/mfg/manifest.webmanifest';

export type WebAppManifestIcon = {
  src: string;
  sizes: string;
  type: string;
};

export type WebAppManifest = {
  id: string;
  name: string;
  short_name: string;
  description?: string;
  start_url: string;
  scope: string;
  display: 'standalone';
  orientation: 'portrait';
  theme_color: string;
  background_color: string;
  icons: WebAppManifestIcon[];
};

const ICONS: WebAppManifestIcon[] = [
  { src: '/content/images/my-app-store-icon-192.png', sizes: '192x192', type: 'image/png' },
  { src: '/content/images/my-app-store-icon-256.png', sizes: '256x256', type: 'image/png' },
  { src: '/content/images/my-app-store-icon-384.png', sizes: '384x384', type: 'image/png' },
  { src: '/content/images/my-app-store-icon-512.png', sizes: '512x512', type: 'image/png' },
];

export const GATEWAY_MANIFEST: WebAppManifest = {
  id: '/',
  name: 'My Portfolio',
  short_name: 'My Portfolio',
  description: 'My Portfolio gateway shell for browsing and managing services.',
  start_url: '/',
  scope: '/',
  display: 'standalone',
  orientation: 'portrait',
  theme_color: '#000000',
  background_color: '#e0e0e0',
  icons: ICONS,
};

export const MFG_MANIFEST: WebAppManifest = {
  id: '/mfg',
  name: 'Mfg',
  short_name: 'Mfg',
  start_url: '/mfg',
  scope: '/mfg',
  display: 'standalone',
  orientation: 'portrait',
  theme_color: '#000000',
  background_color: '#e0e0e0',
  icons: ICONS,
};
