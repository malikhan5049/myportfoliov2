#!/usr/bin/env node
// Determines which application workspaces a PR touches and which checks each
// touched app needs, so CI runs the smallest required test matrix. Emits GitHub
// Actions outputs:
//   targets=[{"app":"gateway","backend":false,"frontend":true}]
//   has_targets=true
//
// Usage: node scripts/ci/changed-scope.mjs <base-sha> <head-sha>
// Exported classifyChangedFiles() is unit-tested in scripts/ci/scripts.test.mjs.

import { execFileSync } from 'node:child_process';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const APPS = ['gateway', 'blog', 'store', 'orders', 'payments', 'mfg'];
const GLOBAL_DEPENDENCY_FILES = new Set(['package-lock.json']);
// Dev-profile-only configuration is never exercised by CI checks.
const IGNORED_APP_FILES = new Set(['src/main/resources/config/application-dev.yml']);
const BACKEND_PREFIXES = ['src/main/java/', 'src/test/java/', 'src/test/resources/', 'src/main/resources/', 'gradle/'];
const BACKEND_FILES = new Set(['build.gradle', 'settings.gradle']);
const FRONTEND_PREFIXES = ['src/main/webapp/', 'src/test/javascript/'];
// App package.json changes are ignored: script-only changes select no targets;
// dependency changes are covered by root package-lock.json (all apps frontend).
const FRONTEND_FILES = new Set([
  'vite.config.ts',
  'vitest.config.ts',
  'cypress.config.ts',
  'module-federation.config.ts',
  'tsconfig.json',
  'tsconfig.vitest.json',
  'postcss.config.js',
  '.postcss.config.js',
]);

export function packageJsonNeedsAllApps(baseText, headText) {
  const normalized = text => {
    try {
      const manifest = JSON.parse(text);
      delete manifest.scripts;
      return JSON.stringify(manifest);
    } catch {
      return null;
    }
  };
  const base = normalized(baseText);
  const head = normalized(headText);
  return base === null || head === null || base !== head;
}

export function classifyChangedFiles(files, { packageJsonNeedsAll = false } = {}) {
  const targets = new Map(APPS.map(app => [app, { app, backend: false, frontend: false }]));
  for (const raw of files) {
    const file = raw.replaceAll('\\', '/');
    // Root dependency manifests invalidate every app's frontend build/tests.
    if (GLOBAL_DEPENDENCY_FILES.has(file) || (file === 'package.json' && packageJsonNeedsAll)) {
      for (const target of targets.values()) {
        target.frontend = true;
      }
      continue;
    }
    // Markdown files are documentation, not app changes.
    if (file.toLowerCase().endsWith('.md')) {
      continue;
    }
    const app = APPS.find(candidate => file.startsWith(`${candidate}/`));
    if (!app) {
      continue;
    }
    const appPath = file.slice(app.length + 1);
    if (IGNORED_APP_FILES.has(appPath)) {
      continue;
    }
    const target = targets.get(app);
    if (BACKEND_PREFIXES.some(prefix => appPath.startsWith(prefix)) || BACKEND_FILES.has(appPath)) {
      target.backend = true;
    } else if (FRONTEND_PREFIXES.some(prefix => appPath.startsWith(prefix)) || FRONTEND_FILES.has(appPath)) {
      target.frontend = true;
    }
  }
  return APPS.map(app => targets.get(app)).filter(target => target.backend || target.frontend);
}

function gitShow(ref, path) {
  try {
    return execFileSync('git', ['show', `${ref}:${path}`], { encoding: 'utf8' });
  } catch {
    return null;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [base, head] = process.argv.slice(2);
  if (!base || !head) {
    console.error('FAIL usage: node scripts/ci/changed-scope.mjs <base-sha> <head-sha>');
    process.exit(2);
  }
  const output = execFileSync('git', ['diff', '--numstat', `${base}...${head}`], {
    encoding: 'utf8',
  });
  const files = output
    .split(/\r?\n/)
    .map(line => line.trim())
    .filter(Boolean)
    .filter(line => {
      const [added, deleted] = line.split('\t');
      return !(added === '0' && deleted === '0'); // ignore mode-only changes
    })
    .map(line => line.split('\t').slice(2).join('\t').split(' => ').pop());
  const packageJsonNeedsAll =
    files.includes('package.json') && packageJsonNeedsAllApps(gitShow(base, 'package.json') ?? '', gitShow(head, 'package.json') ?? '');
  const targets = classifyChangedFiles(files, { packageJsonNeedsAll });
  console.log(`targets=${JSON.stringify(targets)}`);
  console.log(`has_targets=${targets.length > 0}`);
}
