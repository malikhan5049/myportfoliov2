#!/usr/bin/env node
import assert from 'node:assert/strict';
import test from 'node:test';
import { APPS, classifyChangedFiles, packageJsonNeedsAllApps } from './changed-scope.mjs';
import { filterFormatFiles } from './verify-changed-format.mjs';
import {
  filterCrossReferencedOpenIssues,
  findUnclosedReferencedIssues,
  parseClosingIssues,
  parseNonClosingRefs,
  parseReferencedIssues,
  stripCodeFormatting,
} from './verify-pr-closing.mjs';
import { scanText } from '../security-scan.mjs';

const allFrontendOnly = () => APPS.map(app => ({ app, backend: false, frontend: true }));
const allBackendOnly = () => APPS.map(app => ({ app, backend: true, frontend: false }));

test('changed-scope selects only touched apps with per-check targets', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'gateway/src/main/webapp/app.tsx',
      'payments/src/main/java/Foo.java',
      'docs/README.md',
      '.github/workflows/ci.yml',
    ]),
    [
      { app: 'gateway', backend: false, frontend: true },
      { app: 'payments', backend: true, frontend: false },
    ],
  );
});

test('changed-scope ignores similarly prefixed directories and handles docs-only', () => {
  assert.deepEqual(classifyChangedFiles(['mfg-extra/foo.ts', 'docs/guide.md', 'mfg/AGENTS.md', 'gateway/README.md']), []);
});

test('changed-scope selects all apps for root dependency manifests', () => {
  assert.deepEqual(classifyChangedFiles(['package-lock.json']), allFrontendOnly());
  const base = JSON.stringify({ scripts: { a: '1' }, devDependencies: { x: '1' } });
  const scriptOnly = JSON.stringify({ scripts: { a: '2' }, devDependencies: { x: '1' } });
  const depChanged = JSON.stringify({ scripts: { a: '1' }, devDependencies: { x: '2' } });
  assert.equal(packageJsonNeedsAllApps(base, scriptOnly), false);
  assert.equal(packageJsonNeedsAllApps(base, depChanged), true);
  assert.deepEqual(classifyChangedFiles(['package.json'], { packageJsonNeedsAll: false }), []);
  assert.deepEqual(classifyChangedFiles(['package.json'], { packageJsonNeedsAll: true }), allFrontendOnly());
});

test('changed-scope ignores application-dev.yml and app docker files', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'mfg/src/main/resources/config/application-dev.yml',
      'gateway/src/main/resources/config/application-dev.yml',
      'mfg/src/main/docker/Dockerfile',
      'store/Dockerfile',
      'blog/src/main/docker/postgresql.yml',
      'orders/kubernetes/orders-deployment.yml',
    ]),
    [],
  );
});

test('changed-scope backend resources and gradle files trigger backend only', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'orders/src/main/resources/config/application.yml',
      'store/src/test/resources/application-test.yml',
      'blog/src/test/java/com/okta/developer/blog/FooTest.java',
      'mfg/build.gradle',
      'gateway/settings.gradle',
      'payments/gradle/profile_dev.gradle',
    ]),
    allBackendOnly(),
  );
});

test('changed-scope ignores app package.json script-only changes', () => {
  assert.deepEqual(classifyChangedFiles(['mfg/package.json', 'gateway/package.json']), []);
});

test('changed-scope frontend webapp and root configs trigger frontend only', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'store/src/main/webapp/app/index.tsx',
      'store/src/test/javascript/foo.spec.ts',
      'store/vite.config.ts',
      'blog/vitest.config.ts',
      'blog/cypress.config.ts',
      'orders/module-federation.config.ts',
      'payments/tsconfig.json',
      'payments/tsconfig.vitest.json',
      'gateway/postcss.config.js',
      'gateway/.postcss.config.js',
    ]),
    [
      { app: 'gateway', backend: false, frontend: true },
      { app: 'blog', backend: false, frontend: true },
      { app: 'store', backend: false, frontend: true },
      { app: 'orders', backend: false, frontend: true },
      { app: 'payments', backend: false, frontend: true },
    ],
  );
});

test('changed-scope can require both backend and frontend checks for one app', () => {
  assert.deepEqual(
    classifyChangedFiles([
      'gateway/src/main/java/com/okta/developer/gateway/Foo.java',
      'gateway/src/main/webapp/app/app.tsx',
      'payments/src/main/java/Foo.java',
      'payments/vite.config.ts',
    ]),
    [
      { app: 'gateway', backend: true, frontend: true },
      { app: 'payments', backend: true, frontend: true },
    ],
  );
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

test('verify-pr-closing strips fenced code blocks and inline code spans', () => {
  const stripped = stripCodeFormatting('Before\n```js\nCloses #1\n```\nAfter `Closes #2` and ``Closes #3`` end');
  assert.match(stripped, /Before/);
  assert.match(stripped, /After/);
  assert.match(stripped, /end/);
  assert.equal(stripped.includes('Closes #1'), false);
  assert.equal(stripped.includes('Closes #2'), false);
  assert.equal(stripped.includes('Closes #3'), false);
  assert.equal(stripped.split('\n').length, 5);
  assert.equal(parseClosingIssues('~~~\nCloses #4\n~~~\nCloses #5').has(4), false);
  assert.deepEqual([...parseClosingIssues('~~~\nCloses #4\n~~~\nCloses #5')], [5]);
});

test('verify-pr-closing ignores code-formatted closing keywords and references', () => {
  assert.deepEqual([...parseClosingIssues('`Closes #93`')], []);
  assert.deepEqual([...parseClosingIssues('``Closes #93``')], []);
  assert.deepEqual([...parseClosingIssues('```\nCloses #93\n```')], []);
  assert.deepEqual([...parseReferencedIssues('`#93` and `https://github.com/o/r/issues/94`')], []);
  assert.deepEqual([...parseClosingIssues('Closes #93')], [93]);
  assert.deepEqual([...parseNonClosingRefs('`Refs #16`')], []);
  assert.deepEqual([...parseNonClosingRefs('Refs #16')], [16]);
});

test('verify-pr-closing flags backtick-closed issue cross-referenced by the PR', () => {
  const body = 'Closes #1\n`Closes #2`';
  assert.deepEqual(
    findUnclosedReferencedIssues({
      body,
      openIssueNumbers: [1, 2],
      crossReferencedOpenIssues: [2],
    }),
    [2],
  );
});

test('verify-pr-closing parses closing keywords, URLs, colons and case without false matches', () => {
  assert.deepEqual([...parseClosingIssues('Closes #1')], [1]);
  assert.deepEqual([...parseClosingIssues('fixes #2, FIXED #3, Resolve: #4')], [2, 3, 4]);
  assert.deepEqual([...parseClosingIssues('closed #5 and resolves https://github.com/o/r/issues/6')], [5, 6]);
  assert.deepEqual([...parseClosingIssues('This discloses #7 and prefixes #8')], []);
});

test('verify-pr-closing parses explicit non-closing references', () => {
  assert.deepEqual([...parseNonClosingRefs('Refs #16')], [16]);
  assert.deepEqual([...parseNonClosingRefs('Related to #17')], [17]);
  assert.deepEqual([...parseNonClosingRefs('See #18')], [18]);
  assert.deepEqual([...parseNonClosingRefs('Closes #19')], []);
});

test('verify-pr-closing parses referenced issues from # and URLs but ignores pull URLs', () => {
  assert.deepEqual(
    [...parseReferencedIssues('See #10, https://github.com/o/r/issues/11 and https://github.com/o/r/pull/12')].sort((a, b) => a - b),
    [10, 11],
  );
});

test('verify-pr-closing finds unclosed referenced open issues across closing, non-closing and cross-references', () => {
  const body = 'Closes #1\nRefs #2\nRelated to #3\nSee #4\nAlso #5 and #6';
  assert.deepEqual(
    findUnclosedReferencedIssues({
      body,
      openIssueNumbers: [1, 2, 3, 4, 5, 7],
      crossReferencedOpenIssues: [6, 7, 7],
    }),
    [5, 6, 7],
  );
});

test('verify-pr-closing filters cross-referenced open issues, skipping PRs and closed issues', () => {
  const events = [
    { event: 'cross-referenced', source: { issue: { number: 9, state: 'open' } } },
    { event: 'cross-referenced', source: { issue: { number: 9, state: 'open' } } },
    { event: 'cross-referenced', source: { issue: { number: 8, state: 'open' } } },
    { event: 'cross-referenced', source: { issue: { number: 3, state: 'open', pull_request: {} } } },
    { event: 'cross-referenced', source: { issue: { number: 4, state: 'closed' } } },
    { event: 'labeled', source: { issue: { number: 5, state: 'open' } } },
  ];
  assert.deepEqual(filterCrossReferencedOpenIssues(events), [8, 9]);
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
