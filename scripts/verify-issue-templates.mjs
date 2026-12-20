#!/usr/bin/env node
// Validates `.github/ISSUE_TEMPLATE/*.yml` against a subset of the GitHub
// Issue Forms schema (https://docs.github.com/en/communities/using-templates-to-encourage-useful-issues-and-pull-requests/syntax-for-issue-forms).
// The `feature.yml` template must additionally define the field ids that the
// Definition of Ready checklist relies on.
//
// Usage: node scripts/verify-issue-templates.mjs [templates-dir]
// Prints ISSUE_TEMPLATES_OK and exits 0 when everything is valid, otherwise
// prints every FAIL line and exits non-zero.

import { readdirSync, readFileSync } from 'node:fs';
import { basename, dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseDocument } from 'yaml';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const DEFAULT_TEMPLATES_DIR = join(ROOT, '.github', 'ISSUE_TEMPLATE');
const ALLOWED_BODY_TYPES = new Set(['markdown', 'input', 'textarea', 'dropdown', 'checkboxes']);
const ID_PATTERN = /^[a-zA-Z0-9_-]+$/;

export const FEATURE_REQUIRED_FIELD_IDS = [
  'problem',
  'desired-outcome',
  'acceptance-criteria',
  'affected-apps',
  'in-scope',
  'out-of-scope',
  'constraints-assumptions',
  'risk-security-flags',
];

const isMapping = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const isNonEmptyString = value => typeof value === 'string' && value.trim().length > 0;

/**
 * Validates one parsed Issue Forms template object.
 * Returns a list of failure messages; an empty list means valid.
 */
export function validateIssueTemplate(template, { source = 'issue template', requiredFieldIds = [] } = {}) {
  const failures = [];

  if (!isMapping(template)) {
    failures.push(`${source}: top-level document must be a mapping`);
    return failures;
  }

  if (!isNonEmptyString(template.name)) {
    failures.push(`${source}: top-level "name" must be a non-empty string`);
  }
  if (!isNonEmptyString(template.description)) {
    failures.push(`${source}: top-level "description" must be a non-empty string`);
  }

  if (!Array.isArray(template.body) || template.body.length === 0) {
    failures.push(`${source}: "body" must be a non-empty array`);
    return failures;
  }

  const seenIds = new Set();
  const fieldIds = new Set();

  template.body.forEach((item, index) => {
    const at = `${source}: body[${index}]`;

    if (!isMapping(item)) {
      failures.push(`${at} must be a mapping`);
      return;
    }

    if (!ALLOWED_BODY_TYPES.has(item.type)) {
      failures.push(`${at} has invalid type ${JSON.stringify(item.type)}`);
      return;
    }

    if (!isMapping(item.attributes)) {
      failures.push(`${at} "attributes" must be a mapping`);
      return;
    }

    if (item.type === 'markdown') {
      if (!isNonEmptyString(item.attributes.value)) {
        failures.push(`${at} markdown "attributes.value" must be a non-empty string`);
      }
      return;
    }

    if (!isNonEmptyString(item.id) || !ID_PATTERN.test(item.id)) {
      failures.push(`${at} "id" must match ${ID_PATTERN}`);
    } else {
      if (seenIds.has(item.id)) {
        failures.push(`${at} has duplicate id "${item.id}"`);
      }
      seenIds.add(item.id);
      fieldIds.add(item.id);
    }

    if (!isNonEmptyString(item.attributes.label)) {
      failures.push(`${at} "attributes.label" must be a non-empty string`);
    }

    if (item.validations !== undefined) {
      if (!isMapping(item.validations)) {
        failures.push(`${at} "validations" must be a mapping`);
      } else if (typeof item.validations.required !== 'undefined' && typeof item.validations.required !== 'boolean') {
        failures.push(`${at} "validations.required" must be a boolean`);
      }
    }

    if (item.type === 'dropdown') {
      const options = item.attributes.options;
      if (!Array.isArray(options) || options.length === 0) {
        failures.push(`${at} dropdown "attributes.options" must be a non-empty array`);
      } else {
        if (options.some(option => !isNonEmptyString(option))) {
          failures.push(`${at} dropdown options must be non-empty strings`);
        }
        if (new Set(options).size !== options.length) {
          failures.push(`${at} dropdown options must be unique`);
        }
      }
    }

    if (item.type === 'checkboxes') {
      const options = item.attributes.options;
      if (!Array.isArray(options) || options.length === 0) {
        failures.push(`${at} checkboxes "attributes.options" must be a non-empty array`);
      } else {
        options.forEach((option, optionIndex) => {
          if (!isMapping(option) || !isNonEmptyString(option.label)) {
            failures.push(`${at} checkbox options[${optionIndex}] must be a mapping with a non-empty "label"`);
          }
        });
      }
    }
  });

  for (const id of requiredFieldIds) {
    if (!fieldIds.has(id)) {
      failures.push(`${source}: missing required field id "${id}"`);
    }
  }

  return failures;
}

/** Parses YAML source text and validates it, applying the feature template requirements for feature.yml. */
export function validateIssueTemplateSource(sourceText, fileName = 'issue-template.yml') {
  let document;
  try {
    document = parseDocument(sourceText, { prettyErrors: true });
  } catch (error) {
    return [`${fileName}: YAML parse error: ${error.message}`];
  }

  if (document.errors.length > 0) {
    return document.errors.map(error => `${fileName}: YAML parse error: ${error.message}`);
  }

  const template = document.toJS();
  const requiredFieldIds = basename(fileName) === 'feature.yml' ? FEATURE_REQUIRED_FIELD_IDS : [];
  return validateIssueTemplate(template, { source: fileName, requiredFieldIds });
}

/** Validates every YAML template file in the directory; feature.yml must exist. */
export function validateIssueTemplateDirectory(directory = DEFAULT_TEMPLATES_DIR) {
  let entries;
  try {
    entries = readdirSync(directory)
      .filter(entry => entry.endsWith('.yml') || entry.endsWith('.yaml'))
      .sort();
  } catch (error) {
    return [`${directory}: cannot read issue template directory (${error.code ?? error.message})`];
  }

  if (!entries.includes('feature.yml')) {
    return [`${directory}: missing required template "feature.yml"`];
  }

  const failures = [];
  for (const entry of entries) {
    let source;
    try {
      source = readFileSync(join(directory, entry), 'utf8');
    } catch (error) {
      failures.push(`${entry}: cannot read template (${error.code ?? error.message})`);
      continue;
    }
    failures.push(...validateIssueTemplateSource(source, entry));
  }

  return failures;
}

const entryPoint = process.argv[1] ? resolve(process.argv[1]) : '';
if (entryPoint === fileURLToPath(import.meta.url)) {
  const directory = process.argv[2] ? resolve(process.argv[2]) : DEFAULT_TEMPLATES_DIR;
  const failures = validateIssueTemplateDirectory(directory);

  if (failures.length > 0) {
    for (const failure of failures) {
      console.error(`FAIL ${failure}`);
    }
    console.error(`\n${failures.length} issue template check(s) failed.`);
    process.exit(1);
  }

  console.log('ISSUE_TEMPLATES_OK');
}
