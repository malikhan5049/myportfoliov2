#!/usr/bin/env node
import assert from 'node:assert/strict';
import test from 'node:test';
import { APPS, classifyChangedFiles, packageJsonNeedsAllApps } from './changed-scope.mjs';
import { filterFormatFiles } from './verify-changed-format.mjs';
import { scanText } from '../security-scan.mjs';

test('changed-scope selects only touched apps', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'gateway/src/main/webapp/app.tsx',
      'payments/src/main/java/Foo.java',
      'docs/README.md',
      '.github/workflows/ci.yml',
    ]),
    ['gateway', 'payments'],
  );
});

test('changed-scope ignores similarly prefixed directories and handles docs-only', () => {
  assert.deepEqual(classifyChangedFiles(['mfg-extra/foo.ts', 'docs/guide.md', 'mfg/AGENTS.md', 'gateway/README.md']), []);
});

test('changed-scope selects all apps for root dependency manifests', () => {
  assert.deepEqual(classifyChangedFiles(['package-lock.json']), APPS);
  const base = JSON.stringify({ scripts: { a: '1' }, devDependencies: { x: '1' } });
  const scriptOnly = JSON.stringify({ scripts: { a: '2' }, devDependencies: { x: '1' } });
  const depChanged = JSON.stringify({ scripts: { a: '1' }, devDependencies: { x: '2' } });
  assert.equal(packageJsonNeedsAllApps(base, scriptOnly), false);
  assert.equal(packageJsonNeedsAllApps(base, depChanged), true);
  assert.deepEqual(classifyChangedFiles(['package.json'], { packageJsonNeedsAll: false }), []);
  assert.deepEqual(classifyChangedFiles(['package.json'], { packageJsonNeedsAll: true }), APPS);
});

test('changed format filter keeps supported existing files only', () => {
  const exists = file => ['src/a.ts', 'docs/a.md', 'README.md', 'docs/superpowers/retrospectives.md'].includes(file);
  assert.deepEqual(
    filterFormatFiles(
      ['src/a.ts', 'docs/a.md', 'deleted.md', 'image.png', 'package-lock.json', 'docs/superpowers/retrospectives.md'],
      exists,
    ),
    ['src/a.ts', 'docs/a.md'],
  );
});

test('secret scan flags high-confidence token patterns without returning the value', () => {
  const fakeToken = ['ghp', 'A'.repeat(36)].join('_');
  const findings = scanText(`const token = "${fakeToken}";`);
  assert.equal(findings.length, 1);
  assert.equal(findings[0].pattern, 'github-token');
  assert.equal(findings[0].line, 1);
  assert.equal(JSON.stringify(findings).includes(fakeToken), false);
});

test('secret scan ignores synthetic placeholders and scans private-key headers', () => {
  assert.deepEqual(scanText('PAYMENT_TOKEN=SYNTHETIC_SECRET_DO_NOT_USE_12345'), []);
  const header = ['-----BEGIN', 'PRIVATE KEY-----'].join(' ');
  assert.equal(scanText(header)[0]?.pattern, 'private-key');
});
