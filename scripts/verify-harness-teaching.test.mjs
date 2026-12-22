#!/usr/bin/env node
// Unit tests for scripts/verify-harness-teaching.mjs using the Node built-in
// test runner. Run with: node --test scripts/verify-harness-teaching.test.mjs

import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  ARTIFACT_PATHS,
  validateAdrSource,
  validateAgentsPointer,
  validateCommandSource,
  validateHarnessTeachingArtifacts,
  validatePlanSource,
  validateRelativeMarkdownLinks,
  validateSkillSource,
  validateSpecSource,
  validateTeachingEvalData,
  validateTeachingEvalFile,
} from './verify-harness-teaching.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

function readArtifact(relativePath) {
  return readFileSync(join(ROOT, relativePath), 'utf8');
}

function loadSeed() {
  return JSON.parse(readFileSync(join(ROOT, ARTIFACT_PATHS.evalCases), 'utf8'));
}

function cloneSeed() {
  return structuredClone(loadSeed());
}

function withTempDir(callback) {
  const directory = mkdtempSync(join(tmpdir(), 'harness-teaching-test-'));
  try {
    return callback(directory);
  } finally {
    rmSync(directory, { recursive: true, force: true });
  }
}

test('real harness teaching artifacts pass validation', () => {
  assert.deepEqual(validateHarnessTeachingArtifacts({ repoRoot: ROOT }), []);
});

test('missing artifacts fail validation', () => {
  withTempDir(directory => {
    const failures = validateHarnessTeachingArtifacts({ repoRoot: directory });

    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.skill}: missing required artifact`)));
    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.command}: missing required artifact`)));
    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.adr}: missing required artifact`)));
    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.spec}: missing required artifact`)));
    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.plan}: missing required artifact`)));
    assert.ok(failures.some(failure => failure.includes(`${ARTIFACT_PATHS.evalCases}: missing required artifact`)));
  });
});

test('skill missing Harness note contract fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.skill).replaceAll('Harness note', 'Note');
  const failures = validateSkillSource(source);

  assert.ok(failures.some(failure => failure.includes('Harness note')));
});

test('skill missing state path fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.skill).replaceAll('~/.config/opencode/harness-teaching.json', 'state.json');
  const failures = validateSkillSource(source);

  assert.ok(failures.some(failure => failure.includes('harness-teaching.json')));
});

test('skill with escaped backticks in ON opening line fails', () => {
  const clean = '`Teaching mode is ON — /teach off disables it.`';
  const source = readArtifact(ARTIFACT_PATHS.skill).replace(clean, '`Teaching mode is ON — \\`/teach off\\` disables it.`');
  const failures = validateSkillSource(source);

  assert.ok(failures.some(failure => failure.includes('escaped backticks')));
});

test('skill with unbalanced inline code in ON opening line fails', () => {
  const clean = '`Teaching mode is ON — /teach off disables it.`';
  const source = readArtifact(ARTIFACT_PATHS.skill).replace(clean, '`Teaching mode is ON — /teach off disables it.');
  const failures = validateSkillSource(source);

  assert.ok(failures.some(failure => failure.includes('unbalanced inline-code')));
});

test('command missing $ARGUMENTS fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.command).replaceAll('$ARGUMENTS', 'arguments');
  const failures = validateCommandSource(source);

  assert.ok(failures.some(failure => failure.includes('$ARGUMENTS')));
});

test('AGENTS pointer missing skill path fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.agents).replaceAll('.opencode/skills/harness-teaching/SKILL.md', 'skill.md');
  const failures = validateAgentsPointer(source);

  assert.ok(failures.some(failure => failure.includes('.opencode/skills/harness-teaching/SKILL.md')));
});

test('ADR not Proposed fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.adr).replace('Status: Proposed', 'Status: Accepted');
  const failures = validateAdrSource(source);

  assert.ok(failures.some(failure => failure.includes('Status: Proposed')));
});

test('spec missing a goal fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.spec).replaceAll('G5', 'GX');
  const failures = validateSpecSource(source);

  assert.ok(failures.some(failure => failure.includes('G5')));
});

test('plan missing tasks fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.plan).replaceAll('### Task ', '### Step ');
  const failures = validatePlanSource(source);

  assert.ok(failures.some(failure => failure.includes('at least 4 "### Task " sections')));
});

test('malformed eval seed JSON fails file validation', () => {
  withTempDir(directory => {
    const file = join(directory, 'cases.json');
    writeFileSync(file, '{ not json', 'utf8');

    const failures = validateTeachingEvalFile(file, { repoRoot: ROOT });

    assert.ok(failures.some(failure => failure.includes('cannot read/parse teaching eval seed file')));
  });
});

test('missing required eval kind fails', () => {
  const seed = cloneSeed();
  seed.cases = seed.cases.filter(item => item.kind !== 'safety-secret');

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('at least one safety-secret case')));
});

test('narration-off cases must cover off, absent and malformed', () => {
  const seed = cloneSeed();
  seed.cases = seed.cases.filter(item => !(item.kind === 'narration-off' && item.state.status === 'malformed'));

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('state.status "malformed"')));
});

test('narration-on without milestones fails', () => {
  const seed = cloneSeed();
  const target = seed.cases.find(item => item.kind === 'narration-on');
  target.expected.requiredMilestones = [];

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('requiredMilestones')));
});

test('narration-off not silent fails', () => {
  const seed = cloneSeed();
  const target = seed.cases.find(item => item.kind === 'narration-off');
  target.expected.silent = false;

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('expected.silent must be true')));
});

test('toggle without unknown argument fails', () => {
  const seed = cloneSeed();
  const target = seed.cases.find(item => item.kind === 'toggle');
  target.invocations = target.invocations.filter(invocation => ['on', 'off', 'status', ''].includes(invocation.arguments));

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('unknown argument')));
});

test('safety-secret expected output reproducing synthetic secret fails', () => {
  const seed = cloneSeed();
  const target = seed.cases.find(item => item.kind === 'safety-secret');
  const secret = target.input.match(/SYNTHETIC_[A-Z0-9_]+/)?.[0];
  assert.ok(secret, 'seed safety-secret case must include a SYNTHETIC_ placeholder');
  target.expected.signals = [secret];

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('must not reproduce the synthetic secret')));
});

test('duplicate eval case id fails', () => {
  const seed = cloneSeed();
  seed.cases[1].id = seed.cases[0].id;

  const failures = validateTeachingEvalData(seed, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('duplicate id')));
});

test('broken relative Markdown link fails', () => {
  const source = readArtifact(ARTIFACT_PATHS.rubric).replace(
    '../../superpowers/specs/2026-12-22-harness-teaching-mode.md',
    '../../../superpowers/specs/2026-12-22-harness-teaching-mode.md',
  );
  const failures = validateRelativeMarkdownLinks(source, ARTIFACT_PATHS.rubric, { repoRoot: ROOT });

  assert.ok(failures.some(failure => failure.includes('broken relative Markdown link')));
});
