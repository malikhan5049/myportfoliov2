import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseDocument } from 'yaml';

export const APP_KEYS = Object.freeze(['gateway', 'blog', 'store', 'orders', 'payments', 'mfg']);
export const CONFIG_PATH = 'docs/agentic-sdlc/projects.yml';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const VALID_SCOPES = new Set([...APP_KEYS, 'cross-cutting']);

const isMapping = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const isNonEmptyString = value => typeof value === 'string' && value.trim().length > 0;

function isProjectNumber(value) {
  return value === null || value === undefined || (Number.isInteger(value) && value > 0);
}

function validateEntry(label, entry, { requireEnabled }) {
  const failures = [];
  if (!isMapping(entry)) {
    return [`FAIL ${label}: must be a mapping`];
  }
  if (requireEnabled || 'enabled' in entry) {
    if (typeof entry.enabled !== 'boolean') {
      failures.push(`FAIL ${label}.enabled: must be a boolean`);
    }
  }
  const enabled = entry.enabled === true;
  if (enabled && !isNonEmptyString(entry.title)) {
    failures.push(`FAIL ${label}.title: enabled entry requires a non-empty title`);
  }
  if (!isProjectNumber(entry.project_number)) {
    failures.push(`FAIL ${label}.project_number: must be null, absent, or a positive integer`);
  }
  return failures;
}

export function validateProjectsConfig(config) {
  if (!isMapping(config)) {
    return ['FAIL config: must be a mapping'];
  }
  const failures = [];

  if (config.schema !== 1) {
    failures.push(`FAIL schema: expected 1, got ${JSON.stringify(config.schema)}`);
  }
  if (!isNonEmptyString(config.owner)) {
    failures.push('FAIL owner: must be a non-empty string');
  }
  failures.push(...validateEntry('umbrella', config.umbrella, { requireEnabled: true }));

  if (!isMapping(config.apps)) {
    failures.push('FAIL apps: must be a mapping');
  } else {
    for (const key of Object.keys(config.apps)) {
      if (!APP_KEYS.includes(key)) {
        failures.push(`FAIL apps.${key}: unknown app key`);
      }
    }
    for (const key of APP_KEYS) {
      if (!(key in config.apps)) continue;
      failures.push(...validateEntry(`apps.${key}`, config.apps[key], { requireEnabled: false }));
    }
  }

  return failures;
}

export function parseScopes(value) {
  const parts = String(value ?? '')
    .split(',')
    .map(part => part.trim())
    .filter(Boolean);
  if (parts.length === 0) {
    throw new Error('at least one scope is required');
  }
  const scopes = [];
  for (const part of parts) {
    if (!VALID_SCOPES.has(part)) {
      throw new Error(`unknown scope: ${part}`);
    }
    if (!scopes.includes(part)) scopes.push(part);
  }
  return scopes;
}

function addTarget(scope, entry, projects, skipped) {
  if (!entry || entry.enabled !== true) {
    skipped.push({ scope, reason: 'disabled' });
    return;
  }
  if (entry.project_number === null || entry.project_number === undefined) {
    skipped.push({ scope, reason: 'pending' });
    return;
  }
  projects.push({ scope, title: entry.title, number: entry.project_number });
}

export function resolveTargets(config, scopes) {
  const projects = [];
  const skipped = [];
  const requested = [...scopes];
  const crossCutting = requested.includes('cross-cutting');

  if (!crossCutting) {
    const apps = isMapping(config.apps) ? config.apps : {};
    for (const scope of requested) {
      if (scope === 'umbrella') continue;
      if (!APP_KEYS.includes(scope)) {
        throw new Error(`unknown scope: ${scope}`);
      }
      addTarget(scope, apps[scope], projects, skipped);
    }
  }

  if (requested.length > 0) {
    addTarget('umbrella', config.umbrella, projects, skipped);
  }

  return { scopes: requested, projects, skipped };
}

export function resolveTaskTargets(config, scopes) {
  const requested = [...scopes];
  if (requested.length === 0) {
    throw new Error('at least one scope is required');
  }
  const projects = [];
  const skipped = [];
  const apps = isMapping(config.apps) ? config.apps : {};

  for (const scope of requested) {
    if (scope === 'cross-cutting' || scope === 'umbrella') continue;
    if (!APP_KEYS.includes(scope)) {
      throw new Error(`unknown scope: ${scope}`);
    }
    addTarget(scope, apps[scope], projects, skipped);
  }

  if (requested.includes('cross-cutting')) {
    addTarget('umbrella', config.umbrella, projects, skipped);
  }

  return { scopes: requested, projects, skipped };
}

export function loadProjectsConfig(repoRoot = ROOT) {
  const file = resolve(repoRoot, CONFIG_PATH);
  const doc = parseDocument(readFileSync(file, 'utf8'));
  if (doc.errors.length > 0) {
    throw new Error(doc.errors.map(error => `FAIL parse: ${error.message}`).join('\n'));
  }
  const config = doc.toJS();
  const failures = validateProjectsConfig(config);
  if (failures.length > 0) {
    throw new Error(failures.join('\n'));
  }
  return config;
}
