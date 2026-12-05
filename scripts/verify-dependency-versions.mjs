#!/usr/bin/env node
// Verifies that every workspace in the monorepo declares the same version of
// each UI dependency, that the root `overrides` block agrees with those
// declarations, and that the installed package-lock holds exactly one resolved
// copy of `@module-federation/vite`.
//
// Why this exists: `generator-jhipster@9.4.0` still emits
// `@module-federation/vite@1.21.6` next to Vite 8.3.0. A divergent copy makes
// `React` resolve to `undefined`, `error-boundary.tsx` throws at
// `React.Component` and the app never mounts. The root `overrides` entry is the
// fix; this script is the guard that proves it works.
//
// Usage: node scripts/verify-dependency-versions.mjs
// Prints DEPS_OK and exits 0 when everything agrees, otherwise prints every
// failure and exits non-zero.

import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

const SHARED_DEPS = [
  'react',
  'react-dom',
  'typescript',
  'vite',
  '@vitejs/plugin-react',
  '@module-federation/runtime',
  '@module-federation/vite',
];

const MODULE_FEDERATION_VITE = '@module-federation/vite';

const failures = [];

/** Reads and parses a JSON file, recording a failure and returning null on error. */
function readJson(file, relative) {
  try {
    return JSON.parse(readFileSync(file, 'utf8'));
  } catch (error) {
    failures.push(`${relative}: cannot read package manifest (${error.code ?? error.message})`);
    return null;
  }
}

const rootManifest = readJson(join(ROOT, 'package.json'), 'package.json');
if (rootManifest === null) {
  for (const failure of failures) {
    console.error(`FAIL ${failure}`);
  }
  console.error(`\n${failures.length} dependency check(s) failed.`);
  process.exit(1);
}

const overrides = rootManifest.overrides ?? {};

const workspaceEntries = Array.isArray(rootManifest.workspaces) ? rootManifest.workspaces : (rootManifest.workspaces?.packages ?? []);

/** Relative path of a workspace directory, as declared in the root manifest. */
const workspacePath = workspace => workspace.replace(/^\.\//, '').replace(/\/$/, '');

const workspaces = [];

for (const workspace of workspaceEntries) {
  const relative = workspacePath(workspace);
  const manifest = readJson(join(ROOT, relative, 'package.json'), `${relative}/package.json`);
  if (manifest === null) {
    continue;
  }
  workspaces.push({
    name: manifest.name ?? relative,
    relative,
    merged: { ...manifest.dependencies, ...manifest.devDependencies },
  });
}

// Per-dependency declaration checks: uniqueness across declaring workspaces plus
// agreement with the root override. A workspace that does not declare a UI
// dependency (e.g. a backend-only app) is legitimately absent, never a failure.
for (const dep of SHARED_DEPS) {
  const declaring = workspaces.filter(workspace => workspace.merged[dep] !== undefined);

  if (declaring.length === 0) {
    continue;
  }

  const versions = new Map();
  for (const workspace of declaring) {
    const version = workspace.merged[dep];
    if (!versions.has(version)) {
      versions.set(version, []);
    }
    versions.get(version).push(workspace.name);
  }

  if (versions.size > 1) {
    const summary = [...versions.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([version, apps]) => `${apps.join(', ')}=${version}`)
      .join(', ');
    failures.push(`${dep}: versions differ across workspaces (${summary})`);
  }

  const override = overrides[dep];
  if (override !== undefined) {
    for (const workspace of declaring) {
      const declared = workspace.merged[dep];
      if (declared !== override) {
        failures.push(`${dep}: declared ${declared} does not match root override ${override} (${workspace.name})`);
      }
    }
  }
}

// Resolution check: the package-lock must hold exactly one installed copy of
// @module-federation/vite, at the overridden (or declared) version. A second
// nested copy is the exact failure mode this guard exists to catch.
const expectedVersion =
  overrides[MODULE_FEDERATION_VITE] ??
  workspaces.find(workspace => workspace.merged[MODULE_FEDERATION_VITE] !== undefined)?.merged[MODULE_FEDERATION_VITE];

const lock = readJson(join(ROOT, 'package-lock.json'), 'package-lock.json');
if (lock === null) {
  // readJson already recorded the failure.
} else {
  const packages = lock.packages ?? {};
  const suffix = `/node_modules/${MODULE_FEDERATION_VITE}`;
  const resolved = Object.entries(packages)
    .filter(([path]) => path === `node_modules/${MODULE_FEDERATION_VITE}` || path.endsWith(suffix))
    .map(([, entry]) => entry.version)
    .filter(version => version !== undefined);

  const distinct = [...new Set(resolved)].sort();

  if (resolved.length === 0) {
    failures.push(`${MODULE_FEDERATION_VITE}: no resolved copy in package-lock (expected ${expectedVersion ?? 'a pinned version'})`);
  } else if (distinct.length > 1) {
    failures.push(`${MODULE_FEDERATION_VITE}: ${resolved.length} resolved copies in package-lock (${distinct.join(', ')})`);
  } else if (expectedVersion !== undefined && distinct[0] !== expectedVersion) {
    failures.push(`${MODULE_FEDERATION_VITE}: package-lock resolves ${distinct[0]}, expected ${expectedVersion}`);
  }
}

if (failures.length > 0) {
  for (const failure of failures) {
    console.error(`FAIL ${failure}`);
  }
  console.error(`\n${failures.length} dependency check(s) failed.`);
  process.exit(1);
}

console.log(`DEPS_OK (${workspaces.length} workspaces, ${SHARED_DEPS.length} shared dependencies)`);
