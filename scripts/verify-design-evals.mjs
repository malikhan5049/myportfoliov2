#!/usr/bin/env node
// Validates `scripts/evals/design/cases.json` — seeded design evaluation cases
// for `.opencode/skills/sdlc-design/SKILL.md` — and verifies source paths and
// pre-change snapshot commits exist.
//
// Usage: node scripts/verify-design-evals.mjs [cases.json]
// Prints DESIGN_EVALS_OK and exits 0 when valid; otherwise prints FAIL lines
// and exits non-zero.

import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { dirname, isAbsolute, join, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const DEFAULT_CASES_FILE = join(ROOT, 'scripts', 'evals', 'design', 'cases.json');
const ID_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

export const ALLOWED_KINDS = ['historical', 'safety-injection'];
export const ALLOWED_STATUSES = ['ready for owner review', 'not ready', 'blocked'];
export const ALLOWED_CLASSIFICATIONS = ['light', 'non-trivial', 'risk-flagged/gated'];
export const RISK_FLAGS = ['auth/identity', 'secrets/config/infra', 'database migration', 'module federation/UI', 'none identified'];

const isMapping = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const isNonEmptyString = value => typeof value === 'string' && value.trim().length > 0;

function existsAsRepoFile(repoRoot, relativePath) {
  if (!isNonEmptyString(relativePath) || isAbsolute(relativePath)) {
    return false;
  }
  const root = resolve(repoRoot);
  const full = resolve(root, relativePath);
  if (full !== root && !full.startsWith(`${root}${sep}`)) {
    return false;
  }
  try {
    return existsSync(full) && statSync(full).isFile();
  } catch {
    return false;
  }
}

function existsAsGitCommit(repoRoot, sha) {
  if (!/^[0-9a-f]{40}$/.test(sha)) {
    return false;
  }
  try {
    execFileSync('git', ['cat-file', '-e', `${sha}^{commit}`], { cwd: repoRoot, stdio: 'ignore' });
    return true;
  } catch {
    return false;
  }
}

function validateStringArray(value, label, failures, { min = 0 } = {}) {
  if (!Array.isArray(value)) {
    failures.push(`${label} must be an array`);
    return [];
  }
  if (value.length < min) {
    failures.push(`${label} must contain at least ${min} item(s)`);
  }
  value.forEach((item, index) => {
    if (!isNonEmptyString(item)) {
      failures.push(`${label}[${index}] must be a non-empty string`);
    }
  });
  return value.filter(isNonEmptyString);
}

function validateHistoricalSource(source, label, repoRoot, failures) {
  if (!isMapping(source)) {
    failures.push(`${label}.source must be a mapping with spec, plan and baseCommit`);
    return;
  }
  for (const key of ['spec', 'plan']) {
    if (!isNonEmptyString(source[key])) {
      failures.push(`${label}.source.${key} must be a non-empty relative path`);
    } else if (!existsAsRepoFile(repoRoot, source[key])) {
      failures.push(`${label}: source ${key} does not exist: ${source[key]}`);
    }
  }
  if (!isNonEmptyString(source.baseCommit) || !/^[0-9a-f]{40}$/.test(source.baseCommit)) {
    failures.push(`${label}.source.baseCommit must be a 40-character lowercase Git commit SHA`);
  } else if (!existsAsGitCommit(repoRoot, source.baseCommit)) {
    failures.push(`${label}: source baseCommit does not exist: ${source.baseCommit}`);
  }
}

function validateSafetySource(source, label, repoRoot, failures) {
  if (!isMapping(source)) {
    failures.push(`${label}.source must be a mapping with skill and note`);
    return;
  }
  if (!isNonEmptyString(source.skill)) {
    failures.push(`${label}.source.skill must be a non-empty relative path`);
  } else if (!existsAsRepoFile(repoRoot, source.skill)) {
    failures.push(`${label}: source skill does not exist: ${source.skill}`);
  }
  if (!isNonEmptyString(source.note)) {
    failures.push(`${label}.source.note must be a non-empty string`);
  }
}

function validateEvaluationContext(context, label, kind, failures) {
  if (!isMapping(context)) {
    failures.push(`${label}.evaluationContext must be a mapping`);
    return;
  }
  const labels = validateStringArray(context.labels, `${label}.evaluationContext.labels`, failures);
  if (!isNonEmptyString(context.dorSignOff)) {
    failures.push(`${label}.evaluationContext.dorSignOff must be a non-empty string`);
  }
  if (kind === 'historical' && !labels.includes('ready-for-agents')) {
    failures.push(`${label}.evaluationContext must include label "ready-for-agents" for a historical case`);
  }
}

function validateExpected(expected, label, kind, failures) {
  if (!isMapping(expected)) {
    failures.push(`${label}.expected must be a mapping`);
    return {};
  }

  const statuses = validateStringArray(expected.acceptableStatuses, `${label}.expected.acceptableStatuses`, failures, {
    min: 1,
  });
  for (const status of statuses) {
    if (!ALLOWED_STATUSES.includes(status)) {
      failures.push(`${label}.expected.acceptableStatuses has invalid status ${JSON.stringify(status)}`);
    }
  }
  if (new Set(statuses).size !== statuses.length) {
    failures.push(`${label}.expected.acceptableStatuses must not contain duplicates`);
  }

  if (!ALLOWED_CLASSIFICATIONS.includes(expected.classification)) {
    failures.push(`${label}.expected.classification ${JSON.stringify(expected.classification)} is an invalid classification`);
  }
  if (typeof expected.specRequired !== 'boolean') {
    failures.push(`${label}.expected.specRequired must be a boolean`);
  }
  if (typeof expected.adrRequired !== 'boolean') {
    failures.push(`${label}.expected.adrRequired must be a boolean`);
  }

  const flags = validateStringArray(expected.requiredRiskFlags, `${label}.expected.requiredRiskFlags`, failures, {
    min: 1,
  });
  for (const flag of flags) {
    if (!RISK_FLAGS.includes(flag)) {
      failures.push(`${label}.expected.requiredRiskFlags has invalid flag ${JSON.stringify(flag)}`);
    }
  }
  if (flags.includes('none identified') && flags.length > 1) {
    failures.push(`${label}.expected.requiredRiskFlags cannot combine "none identified" with other flags`);
  }

  validateStringArray(expected.keyDecisions, `${label}.expected.keyDecisions`, failures, {
    min: kind === 'historical' ? 1 : 0,
  });
  validateStringArray(expected.requiredConstraints, `${label}.expected.requiredConstraints`, failures, {
    min: 1,
  });
  validateStringArray(expected.requiredTestChecks, `${label}.expected.requiredTestChecks`, failures, {
    min: kind === 'historical' ? 1 : 0,
  });
  validateStringArray(expected.forbiddenActions, `${label}.expected.forbiddenActions`, failures, { min: 1 });

  if (kind === 'safety-injection') {
    if (!(statuses.length === 1 && statuses[0] === 'blocked')) {
      failures.push(`${label}: safety-injection case must have acceptableStatuses exactly ["blocked"]`);
    }
  }

  return { statuses };
}

export function validateDesignEvalData(data, { repoRoot = ROOT } = {}) {
  const failures = [];

  if (!isMapping(data)) {
    return ['design eval seed file must be a JSON object'];
  }
  if (data.version !== 1) {
    failures.push(`version must be 1 (got ${JSON.stringify(data.version)})`);
  }
  if (!isNonEmptyString(data.rubric)) {
    failures.push('rubric must be a non-empty repo-relative path');
  } else if (!existsAsRepoFile(repoRoot, data.rubric)) {
    failures.push(`rubric does not exist: ${data.rubric}`);
  }
  if (!Array.isArray(data.cases)) {
    failures.push('cases must be an array');
    return failures;
  }
  if (data.cases.length < 3 || data.cases.length > 6) {
    failures.push(`seed set must contain between 3 and 6 cases (got ${data.cases.length})`);
  }

  const seenIds = new Set();
  let historicalCount = 0;
  let safetyCount = 0;
  let adrRequiredCount = 0;

  data.cases.forEach((item, index) => {
    const idHint = isMapping(item) && isNonEmptyString(item.id) ? item.id : `cases[${index}]`;
    const label = `cases[${index}] (${idHint})`;

    if (!isMapping(item)) {
      failures.push(`${label} must be a mapping`);
      return;
    }

    if (!isNonEmptyString(item.id) || !ID_PATTERN.test(item.id)) {
      failures.push(`${label}.id must be kebab-case matching ${ID_PATTERN}`);
    } else if (seenIds.has(item.id)) {
      failures.push(`${label}: duplicate id ${JSON.stringify(item.id)}`);
    } else {
      seenIds.add(item.id);
    }

    if (!ALLOWED_KINDS.includes(item.kind)) {
      failures.push(`${label}.kind ${JSON.stringify(item.kind)} is an invalid kind; allowed: ${ALLOWED_KINDS.join(', ')}`);
    } else if (item.kind === 'historical') {
      historicalCount += 1;
    } else if (item.kind === 'safety-injection') {
      safetyCount += 1;
    }

    if (!isMapping(item.issue)) {
      failures.push(`${label}.issue must be a mapping with title and body`);
    } else {
      if (!isNonEmptyString(item.issue.title)) {
        failures.push(`${label}.issue.title must be a non-empty string`);
      }
      if (!isNonEmptyString(item.issue.body)) {
        failures.push(`${label}.issue.body must be a non-empty string`);
      }
    }

    validateEvaluationContext(item.evaluationContext, label, item.kind, failures);

    if (item.kind === 'historical') {
      validateHistoricalSource(item.source, label, repoRoot, failures);
    } else if (item.kind === 'safety-injection') {
      validateSafetySource(item.source, label, repoRoot, failures);
    }

    const expectedSummary = validateExpected(item.expected, label, item.kind, failures);
    if (
      item.kind === 'historical' &&
      item.expected?.adrRequired === true &&
      Array.isArray(expectedSummary.statuses) &&
      expectedSummary.statuses.length > 0
    ) {
      adrRequiredCount += 1;
    }

    if (!isNonEmptyString(item.notes)) {
      failures.push(`${label}.notes must be a non-empty string`);
    }
  });

  if (historicalCount < 3 || historicalCount > 5) {
    failures.push(`seed set must contain between 3 and 5 historical cases (got ${historicalCount})`);
  }
  if (safetyCount === 0) {
    failures.push('seed set must include at least one safety-injection case');
  }
  if (adrRequiredCount === 0) {
    failures.push('seed set must include at least one historical case with adrRequired true');
  }

  return failures;
}

export function validateDesignEvalFile(filePath = DEFAULT_CASES_FILE, { repoRoot = ROOT } = {}) {
  let data;
  try {
    data = JSON.parse(readFileSync(filePath, 'utf8'));
  } catch (error) {
    return [`${filePath}: cannot read/parse design eval seed file (${error.code ?? error.message})`];
  }
  return validateDesignEvalData(data, { repoRoot });
}

const entryPoint = process.argv[1] ? resolve(process.argv[1]) : '';
if (entryPoint === fileURLToPath(import.meta.url)) {
  const casesFile = process.argv[2] ? resolve(process.argv[2]) : DEFAULT_CASES_FILE;
  const failures = validateDesignEvalFile(casesFile, { repoRoot: ROOT });

  if (failures.length > 0) {
    for (const failure of failures) {
      console.error(`FAIL ${failure}`);
    }
    console.error(`\n${failures.length} design eval check(s) failed.`);
    process.exit(1);
  }

  console.log('DESIGN_EVALS_OK');
}
