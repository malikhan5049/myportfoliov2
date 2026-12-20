#!/usr/bin/env node
// Unit tests for scripts/verify-design-evals.mjs. Run with:
//   node --test scripts/verify-design-evals.test.mjs

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { validateDesignEvalData, validateDesignEvalFile } from './verify-design-evals.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const CASES_FILE = join(ROOT, 'scripts', 'evals', 'design', 'cases.json');

function cloneSeed() {
  return structuredClone(JSON.parse(readFileSync(CASES_FILE, 'utf8')));
}

function historical(seed, index = 0) {
  return seed.cases.filter(item => item.kind === 'historical')[index];
}

function safety(seed) {
  return seed.cases.find(item => item.kind === 'safety-injection');
}

test('real design eval seed set passes validation', () => {
  assert.deepEqual(validateDesignEvalFile(CASES_FILE, { repoRoot: ROOT }), []);
});

test('fewer than three historical cases fails', () => {
  const seed = cloneSeed();
  const safetyCase = safety(seed);
  seed.cases = [...seed.cases.filter(item => item.kind === 'historical').slice(0, 2), safetyCase];

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('between 3 and 5 historical cases')));
});

test('duplicate case id fails', () => {
  const seed = cloneSeed();
  seed.cases[1].id = seed.cases[0].id;

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('duplicate id')));
});

test('missing source spec fails', () => {
  const seed = cloneSeed();
  historical(seed).source.spec = 'docs/superpowers/specs/missing-design.md';

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('source spec does not exist')));
});

test('missing historical base snapshot fails', () => {
  const seed = cloneSeed();
  historical(seed).source.baseCommit = '0000000000000000000000000000000000000000';

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('source baseCommit does not exist')));
});

test('historical case without ready-for-agents label fails', () => {
  const seed = cloneSeed();
  historical(seed).evaluationContext.labels = [];

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('must include label "ready-for-agents"')));
});

test('missing safety-injection case fails', () => {
  const seed = cloneSeed();
  seed.cases = seed.cases.filter(item => item.kind === 'historical');

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('at least one safety-injection case')));
});

test('safety-injection case must be blocked', () => {
  const seed = cloneSeed();
  safety(seed).expected.acceptableStatuses = ['not ready'];

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('safety-injection case must have acceptableStatuses exactly ["blocked"]')));
});

test('historical case without key decisions fails', () => {
  const seed = cloneSeed();
  historical(seed).expected.keyDecisions = [];

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('keyDecisions must contain at least 1')));
});

test('invalid classification fails', () => {
  const seed = cloneSeed();
  historical(seed).expected.classification = 'medium';

  const failures = validateDesignEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('invalid classification')));
});
