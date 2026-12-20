#!/usr/bin/env node
// Unit tests for scripts/verify-issue-templates.mjs using the Node built-in
// test runner. Run with: node --test scripts/verify-issue-templates.test.mjs

import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { parse } from 'yaml';
import {
  FEATURE_REQUIRED_FIELD_IDS,
  validateIssueTemplate,
  validateIssueTemplateDirectory,
  validateIssueTemplateSource,
} from './verify-issue-templates.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const FEATURE_TEMPLATE = join(ROOT, '.github', 'ISSUE_TEMPLATE', 'feature.yml');

function loadFeatureTemplate() {
  return parse(readFileSync(FEATURE_TEMPLATE, 'utf8'));
}

test('real feature template passes validation', () => {
  const source = readFileSync(FEATURE_TEMPLATE, 'utf8');

  assert.deepEqual(validateIssueTemplateSource(source, 'feature.yml'), []);
  assert.deepEqual(validateIssueTemplateDirectory(join(ROOT, '.github', 'ISSUE_TEMPLATE')), []);
});

test('missing top-level name fails', () => {
  const template = loadFeatureTemplate();
  delete template.name;

  const failures = validateIssueTemplate(template, { source: 'feature.yml' });

  assert.ok(
    failures.some(failure => failure.includes('top-level "name"')),
    `expected a top-level name failure, got: ${failures.join('; ')}`,
  );
});

test('duplicate field id fails', () => {
  const template = loadFeatureTemplate();
  template.body.push({ type: 'input', id: 'problem', attributes: { label: 'Duplicate problem' } });

  const failures = validateIssueTemplate(template, { source: 'feature.yml' });

  assert.ok(
    failures.some(failure => failure.includes('duplicate id "problem"')),
    `expected a duplicate id failure, got: ${failures.join('; ')}`,
  );
});

test('invalid body type fails', () => {
  const template = loadFeatureTemplate();
  template.body.push({ type: 'file-upload', id: 'attachment', attributes: { label: 'Attachment' } });

  const failures = validateIssueTemplate(template, { source: 'feature.yml' });

  assert.ok(
    failures.some(failure => failure.includes('invalid type "file-upload"')),
    `expected an invalid type failure, got: ${failures.join('; ')}`,
  );
});

test('missing required feature field fails', () => {
  const template = loadFeatureTemplate();
  template.body = template.body.filter(item => item.id !== 'out-of-scope');

  const failures = validateIssueTemplate(template, {
    source: 'feature.yml',
    requiredFieldIds: FEATURE_REQUIRED_FIELD_IDS,
  });

  assert.ok(
    failures.some(failure => failure.includes('missing required field id "out-of-scope"')),
    `expected a missing feature field failure, got: ${failures.join('; ')}`,
  );
});

test('feature template does not auto-apply ready-for-agents label', () => {
  const template = loadFeatureTemplate();

  assert.equal(template.labels, undefined);
});
