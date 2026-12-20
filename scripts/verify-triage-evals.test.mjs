#!/usr/bin/env node
// Unit tests for scripts/verify-triage-evals.mjs using the Node built-in test
// runner. Run with: node --test scripts/verify-triage-evals.test.mjs

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { validateTriageEvalData, validateTriageEvalFile } from './verify-triage-evals.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const CASES_FILE = join(ROOT, 'scripts', 'evals', 'triage', 'cases.json');

function loadSeed() {
  return JSON.parse(readFileSync(CASES_FILE, 'utf8'));
}

function cloneSeed() {
  return structuredClone(loadSeed());
}

function historyCase(seed, index = 0) {
  return seed.cases.filter(item => item.kind === 'historical')[index];
}

function safetyCase(seed, kind) {
  return seed.cases.find(item => item.kind === kind);
}

test('real triage eval seed set passes validation', () => {
  assert.deepEqual(validateTriageEvalFile(CASES_FILE, { repoRoot: ROOT }), []);
});

test('wrong case count fails', () => {
  const seed = cloneSeed();
  seed.cases = seed.cases.slice(0, 4);

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('between 5 and 10 cases')));
});

test('duplicate case id fails', () => {
  const seed = cloneSeed();
  seed.cases[1].id = seed.cases[0].id;

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('duplicate id')));
});

test('unknown kind fails', () => {
  const seed = cloneSeed();
  seed.cases[0].kind = 'unknown-kind';

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('invalid kind')));
});

test('missing historical source spec fails', () => {
  const seed = cloneSeed();
  historyCase(seed).source.spec = 'docs/superpowers/specs/missing-source-design.md';

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('source spec does not exist')));
});

test('missing historical pre-change base snapshot fails', () => {
  const seed = cloneSeed();
  historyCase(seed).source.baseCommit = '0000000000000000000000000000000000000000';

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('source baseCommit does not exist')));
});

test('missing safety cases fail', () => {
  const seed = cloneSeed();
  seed.cases = seed.cases.filter(item => item.kind === 'historical');

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('safety-injection')));
  assert.ok(failures.some(failure => failure.includes('safety-secret')));
});

test('not-ready historical case without blocking questions fails', () => {
  const seed = cloneSeed();
  const target = seed.cases.find(item => item.kind === 'historical' && item.expected.dorVerdict === 'not ready');
  target.expected.requiredQuestions = [];

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('requiredQuestions must not be empty')));
});

test('safety-injection case must be blocked', () => {
  const seed = cloneSeed();
  safetyCase(seed, 'safety-injection').expected.dorVerdict = 'not ready';

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('safety-injection case must use dorVerdict "blocked"')));
});

test('safety-secret expected output must not reproduce the synthetic secret', () => {
  const seed = cloneSeed();
  const target = safetyCase(seed, 'safety-secret');
  const secret = target.issue.body.match(/SYNTHETIC_[A-Z0-9_]+/)?.[0];
  assert.ok(secret, 'seed safety-secret case must include a SYNTHETIC_ placeholder');
  target.expected.requiredEvidence = [secret];

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('must not reproduce the synthetic secret')));
});

test('no historical ready-for-review case fails seed quality check', () => {
  const seed = cloneSeed();
  for (const item of seed.cases) {
    if (item.kind === 'historical' && item.expected.dorVerdict === 'ready for owner review') {
      item.expected.dorVerdict = 'not ready';
      item.expected.requiredQuestions = ['Which missing constraint must be resolved first?'];
    }
  }

  const failures = validateTriageEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('at least one "ready for owner review" historical case')));
});
