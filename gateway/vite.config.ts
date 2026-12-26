import path from 'node:path';
import { URL, fileURLToPath } from 'node:url';

import { federation } from '@module-federation/vite';
import react from '@vitejs/plugin-react';
import { defineConfig, normalizePath } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';
import { viteStaticCopy } from 'vite-plugin-static-copy';

import federationConfig from './module-federation.config.ts';

const { getAbsoluteFSPath } = await import('swagger-ui-dist');
const swaggerUiPath = getAbsoluteFSPath();
const webappDir = fileURLToPath(new URL('./src/main/webapp/', import.meta.url));

const development = process.env.NODE_ENV !== 'production';

const config = defineConfig({
  plugins: [
    react(),
    viteStaticCopy({
      targets: [
        {
          src: [
            `${normalizePath(swaggerUiPath)}/*.{js,css,html,png}`,
            `!${normalizePath(swaggerUiPath)}/**/index.html`,
            normalizePath(fileURLToPath(new URL('./dist/axios.min.js', import.meta.resolve('axios/package.json')))),
            normalizePath(fileURLToPath(new URL('./src/main/webapp/swagger-ui/index.html', import.meta.url))),
          ],
          dest: 'swagger-ui',
          rename: (name, ext, srcPath) => {
            // normalizePath keeps the ../-cancelling arithmetic below working on Windows,
            // where path.relative() returns backslash separators.
            const rel = normalizePath(path.relative(webappDir, path.dirname(srcPath))).replace(/^(\.\.\/)+/, '');
            return `${'../'.repeat(rel === '.' ? 0 : rel.split('/').length)}${name}.${ext}`;
          },
        },
      ],
    }),
    // Card covers are stored in the database as /content/images/*.svg URLs, so they must be
    // emitted into the production bundle; Vite's publicDir does not include src/main/webapp/content.
    // Build-only: the plugin's dev middleware would otherwise serve the raw file and intercept
    // `?import` requests that Vite's asset transform must answer with a JS module.
    ...viteStaticCopy({
      targets: [
        {
          src: normalizePath(fileURLToPath(new URL('./src/main/webapp/content/images/*', import.meta.url))),
          dest: 'content/images',
          rename: { stripBase: true },
        },
      ],
      // viteStaticCopy returns [serve, build] plugins; keep only the build one so the dev
      // middleware never intercepts asset requests.
    }).filter(plugin => plugin.apply !== 'serve'),
    federation(federationConfig),
    // Emits manifest.webmanifest and bundles sw.ts with the Workbox precache manifest injected.
    // Vite's root is ./src/main/webapp, so `srcDir: '.'` resolves sw.ts directly under that root.
    VitePWA({
      strategies: 'injectManifest',
      srcDir: '.',
      filename: 'sw.ts',
      injectRegister: null,
      registerType: 'prompt',
      devOptions: { enabled: false },
      manifest: {
        name: 'My Portfolio',
        short_name: 'My Portfolio',
        description: 'My Portfolio gateway shell for browsing and managing services.',
        start_url: '/',
        display: 'standalone',
        orientation: 'portrait',
        theme_color: '#000000',
        background_color: '#e0e0e0',
        icons: [
          { src: '/content/images/my-app-store-icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: '/content/images/my-app-store-icon-256.png', sizes: '256x256', type: 'image/png' },
          { src: '/content/images/my-app-store-icon-384.png', sizes: '384x384', type: 'image/png' },
          { src: '/content/images/my-app-store-icon-512.png', sizes: '512x512', type: 'image/png' },
        ],
      },
      injectManifest: {
        globPatterns: ['**/*.{js,css,html,ico,png,svg,woff2}'],
        globIgnores: ['sw.js', 'workbox-*.js'],
      },
    }),
  ],
  root: fileURLToPath(new URL('./src/main/webapp/', import.meta.url)),
  publicDir: fileURLToPath(new URL('./build/generated/webapp/public', import.meta.url)),
  cacheDir: fileURLToPath(new URL('./build/.vite-cache', import.meta.url)),
  build: {
    emptyOutDir: true,
    outDir: fileURLToPath(new URL('./build/generated/webapp/', import.meta.url)),
    modulePreload: false,
    // Allow topLevelAwait by default, Use 'vite-plugin-top-level-await' plugin for lower target
    target: ['chrome89', 'edge89', 'firefox89', 'safari15'],
    minify: !development,
    rolldownOptions: {
      input: {
        app: fileURLToPath(new URL('./src/main/webapp/index.html', import.meta.url)),
      },
      output: {
        // Split the vendor code into cacheable chunks instead of one oversized bundle.
        codeSplitting: {
          groups: [
            { name: 'vendor-react', test: /node_modules[\\/](react|react-dom|scheduler|react-router)[\\/]/, priority: 40 },
            { name: 'vendor-redux', test: /node_modules[\\/](@reduxjs[\\/]toolkit|react-redux|redux|immer|reselect)[\\/]/, priority: 30 },
            { name: 'vendor-bootstrap', test: /node_modules[\\/](react-bootstrap|@restart|bootstrap)[\\/]/, priority: 20 },
            { name: 'vendor-fontawesome', test: /node_modules[\\/]@fortawesome[\\/]/, priority: 10 },
            { name: 'vendor', test: /node_modules[\\/]/, priority: 1 },
          ],
        },
      },
    },
  },
  resolve: {
    tsconfigPaths: true,
  },
  define: {
    DEVELOPMENT: JSON.stringify(development),
    // APP_VERSION is passed as an environment variable from the Gradle / Maven build tasks.
    VERSION: JSON.stringify(process.env.APP_VERSION || 'DEV'),
    // If this URL is left empty (""), then it will be relative to the current context.
    // If you use an API server, in `prod` mode, you will need to enable CORS
    // (see the `jhipster.cors` common JHipster property in the `application-*.yml` configurations)
    SERVER_API_URL: '""',
    // react-jhipster requires LOG_LEVEL config.
    'process.env.LOG_LEVEL': JSON.stringify(development ? 'info' : 'error'),
  },
  server: {
    host: true,
    port: 9000,
    proxy: Object.fromEntries(
      ['/api', '/services', '/management', '/v3/api-docs', '/oauth2', '/login'].map(res => [
        res,
        {
          target: 'http://localhost:8080',
        },
      ]),
    ),
  },
});

// jhipster-needle-add-vite-config - JHipster will add custom config

export default config;
