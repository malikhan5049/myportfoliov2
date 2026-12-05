import { fileURLToPath } from 'node:url';

import { normalizePath } from 'vite';
import { defineConfig, mergeConfig } from 'vitest/config';

import viteConfig from './vite.config.ts';

export default mergeConfig(
  viteConfig,
  defineConfig({
    test: {
      globals: true,
      environment: 'happy-dom',
      // Vite's root is src/main/webapp; wiring specs that inspect the shell sources live under src/test/javascript.
      include: [
        'app/**/*.spec.{ts,tsx}',
        // normalizePath keeps the glob valid on Windows, where fileURLToPath returns backslash separators.
        normalizePath(fileURLToPath(new URL('./src/test/javascript/**/*.spec.ts', import.meta.url))),
      ],
      setupFiles: [fileURLToPath(new URL('./src/main/webapp/app/setup-tests.ts', import.meta.url))],
      reporters: ['default', 'vitest-sonar-reporter'],
      outputFile: {
        'vitest-sonar-reporter': fileURLToPath(new URL('./build/test-results/TESTS-results-vitest.xml', import.meta.url)),
      },
      coverage: {
        provider: 'v8',
        statements: 85,
        branches: 75,
        lines: 85,
        reportsDirectory: fileURLToPath(new URL('./build/test-results/lcov-report', import.meta.url)),
      },
    },
  }),
);
