#!/usr/bin/env node
// Prints a deterministic release manifest for a semver version tag.
// Usage: node scripts/release/write-manifest.mjs v0.1.0 > release-manifest.json

import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';

const VERSION_PATTERN = /^v\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?$/;

const version = process.argv[2];
if (!version || !VERSION_PATTERN.test(version)) {
  console.error('FAIL usage: node scripts/release/write-manifest.mjs vMAJOR.MINOR.PATCH[-prerelease]');
  process.exit(2);
}

const root = JSON.parse(readFileSync('package.json', 'utf8'));
const workspaceEntries = Array.isArray(root.workspaces) ? root.workspaces : (root.workspaces?.packages ?? []);
const apps = workspaceEntries.map(workspace => {
  const dir = workspace.replace(/^\.\//, '').replace(/\/$/, '');
  const manifest = JSON.parse(readFileSync(`${dir}/package.json`, 'utf8'));
  return { app: dir, name: manifest.name, version: manifest.version };
});

const commit = execFileSync('git', ['rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
const lockSha256 = createHash('sha256').update(readFileSync('package-lock.json')).digest('hex');

const manifest = {
  version,
  commit,
  generatedFrom: 'scripts/release/write-manifest.mjs',
  apps,
  packageLockSha256: lockSha256,
};

console.log(JSON.stringify(manifest, null, 2));
