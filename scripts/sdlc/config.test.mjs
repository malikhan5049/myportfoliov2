import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { parse } from 'yaml';
import { CONFIG_PATH, loadProjectsConfig, parseScopes, resolveTargets, resolveTaskTargets, validateProjectsConfig } from './config.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const validConfig = () => parse(readFileSync(join(ROOT, CONFIG_PATH), 'utf8'));

test('repo config file is valid', () => {
  assert.deepEqual(validateProjectsConfig(validConfig()), []);
});

test('rejects bad schema, missing owner, unknown app key and enabled app without title', () => {
  const config = validConfig();
  assert.ok(validateProjectsConfig({ ...config, schema: 2 }).some(f => f.includes('schema')));
  assert.ok(validateProjectsConfig({ ...config, owner: '' }).some(f => f.includes('owner')));
  assert.ok(validateProjectsConfig({ ...config, apps: { ...config.apps, weird: { enabled: false } } }).some(f => f.includes('weird')));
  const broken = structuredClone(config);
  delete broken.apps.mfg.title;
  assert.ok(validateProjectsConfig(broken).some(f => f.includes('mfg') && f.includes('title')));
});

test('enabled umbrella with null number is a pending skip, not a validation failure', () => {
  const config = validConfig();
  assert.deepEqual(validateProjectsConfig(config), []);
  const targets = resolveTargets(config, ['mfg']);
  assert.deepEqual(targets.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(targets.skipped, [{ scope: 'umbrella', reason: 'pending' }]);
});

test('routes multi-app scope to enabled app projects + umbrella once, skipping disabled apps', () => {
  const config = validConfig();
  const targets = resolveTargets(config, ['mfg', 'gateway', 'blog']);
  assert.deepEqual(targets.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(targets.skipped, [
    { scope: 'gateway', reason: 'disabled' },
    { scope: 'blog', reason: 'disabled' },
    { scope: 'umbrella', reason: 'pending' },
  ]);
});

test('cross-cutting routes to umbrella only', () => {
  const config = { ...validConfig(), umbrella: { title: 'myportfoliov2 — Portfolio', project_number: 9, enabled: true } };
  const targets = resolveTargets(config, ['cross-cutting']);
  assert.deepEqual(targets.projects, [{ scope: 'umbrella', title: 'myportfoliov2 — Portfolio', number: 9 }]);
  assert.deepEqual(targets.skipped, []);
});

test('parseScopes accepts apps + cross-cutting and rejects unknown or empty', () => {
  assert.deepEqual(parseScopes('mfg, gateway,mfg'), ['mfg', 'gateway']);
  assert.deepEqual(parseScopes('cross-cutting'), ['cross-cutting']);
  assert.throws(() => parseScopes(''), /scope/i);
  assert.throws(() => parseScopes('unknown'), /unknown/i);
});

test('task sub-issues exclude the umbrella for app-only scopes even when umbrella is enabled', () => {
  const config = {
    ...validConfig(),
    umbrella: { title: 'myportfoliov2 - Portfolio', project_number: 9, enabled: true },
  };
  const targets = resolveTaskTargets(config, ['mfg']);
  assert.deepEqual(targets.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(targets.skipped, []);
});

test('task sub-issues target the umbrella for cross-cutting scopes and keep pending/disabled skips', () => {
  const enabledUmbrella = {
    ...validConfig(),
    umbrella: { title: 'myportfoliov2 - Portfolio', project_number: 9, enabled: true },
  };
  const cross = resolveTaskTargets(enabledUmbrella, ['cross-cutting']);
  assert.deepEqual(cross.projects, [{ scope: 'umbrella', title: 'myportfoliov2 - Portfolio', number: 9 }]);
  assert.deepEqual(cross.skipped, []);

  const pendingUmbrella = validConfig();
  const appOnly = resolveTaskTargets(pendingUmbrella, ['mfg']);
  assert.deepEqual(appOnly.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(appOnly.skipped, []);

  const crossPending = resolveTaskTargets(pendingUmbrella, ['cross-cutting']);
  assert.deepEqual(crossPending.projects, []);
  assert.deepEqual(crossPending.skipped, [{ scope: 'umbrella', reason: 'pending' }]);

  const appWithDisabled = resolveTaskTargets(pendingUmbrella, ['mfg', 'gateway']);
  assert.deepEqual(appWithDisabled.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(appWithDisabled.skipped, [{ scope: 'gateway', reason: 'disabled' }]);
});
