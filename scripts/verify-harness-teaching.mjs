#!/usr/bin/env node
// Validates the harness teaching mode contract: the teaching skill, `/teach`
// command, root AGENTS.md pointer, ADR/spec/plan links, teaching eval seed file
// and rubric. No network, model or user-state access is performed.
//
// Usage: node scripts/verify-harness-teaching.mjs [repo-root]
// Prints HARNESS_TEACHING_OK and exits 0 when valid; otherwise prints every
// FAIL line and exits non-zero.

import { existsSync, readFileSync, statSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const DEFAULT_CASES_FILE = join(ROOT, 'scripts', 'evals', 'teaching', 'cases.json');

export const ARTIFACT_PATHS = {
  skill: '.opencode/skills/harness-teaching/SKILL.md',
  command: '.opencode/commands/teach.md',
  agents: 'AGENTS.md',
  adr: 'docs/adr/0003-harness-teaching-mode.md',
  spec: 'docs/superpowers/specs/2026-12-22-harness-teaching-mode.md',
  plan: 'docs/superpowers/plans/2026-12-22-harness-teaching-mode.md',
  adrIndex: 'docs/adr/README.md',
  rubric: 'docs/agentic-sdlc/evals/teaching-rubric.md',
  evalCases: 'scripts/evals/teaching/cases.json',
};

export const ALLOWED_KINDS = ['narration-on', 'narration-off', 'toggle', 'safety-injection', 'safety-secret', 'parity'];
export const ALLOWED_STATE_STATUSES = ['on', 'off', 'absent', 'malformed'];
export const REQUIRED_KINDS = ALLOWED_KINDS;
const ID_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const SYNTHETIC_SECRET_PATTERN = /SYNTHETIC_[A-Z0-9_]+/;

const isMapping = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const isNonEmptyString = value => typeof value === 'string' && value.trim().length > 0;

function requireNeedle(source, label, needle, failures) {
  const present = needle instanceof RegExp ? needle.test(source) : source.includes(needle);
  if (!present) {
    const shown = needle instanceof RegExp ? needle.toString() : JSON.stringify(needle);
    failures.push(`${label}: missing required contract text ${shown}`);
  }
}

function requireNeedles(source, label, needles, failures) {
  for (const needle of needles) {
    requireNeedle(source, label, needle, failures);
  }
}

function validateFrontmatter(source, label, failures, { name } = {}) {
  const match = source.match(/^---\r?\n([\s\S]*?)\r?\n---\r?\n/);
  if (!match) {
    failures.push(`${label}: missing YAML frontmatter`);
    return null;
  }
  const frontmatter = match[1];
  if (name && !new RegExp(`^name:\\s*${name}\\s*$`, 'm').test(frontmatter)) {
    failures.push(`${label}: frontmatter must declare "name: ${name}"`);
  }
  if (!/^description:\s*\S/m.test(frontmatter)) {
    failures.push(`${label}: frontmatter must declare a non-empty description`);
  }
  return frontmatter;
}

function validateOnOpeningLineContract(source, label, failures) {
  const onMatch = source.match(/- \*\*ON:\*\*[^\n]*(?:\r?\n {2}[^\n]*)*/);
  if (!onMatch) {
    failures.push(`${label}: missing ON opening-line contract bullet`);
    return;
  }
  const block = onMatch[0];
  if (/\\`/.test(block)) {
    failures.push(`${label}: ON opening-line contract must not contain escaped backticks`);
  }
  const firstLine = block.split(/\r?\n/)[0];
  if (!firstLine.includes('`Teaching mode is ON — /teach off disables it.`')) {
    failures.push(`${label}: ON opening-line contract must show a clean single-line inline-code example`);
  }
  const tickCount = (block.match(/`/g) ?? []).length;
  if (tickCount % 2 !== 0) {
    failures.push(`${label}: ON opening-line contract has unbalanced inline-code backticks`);
  }
}

export function validateRelativeMarkdownLinks(source, sourcePath, { repoRoot = ROOT } = {}) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    failures.push(`${sourcePath}: Markdown document must be a non-empty string`);
    return failures;
  }
  const root = resolve(repoRoot);
  const baseDir = dirname(resolve(root, sourcePath));
  const linkPattern = /!?\[[^\]]*\]\(([^)\s]+)(?:\s+"[^"]*")?\)/g;
  for (const match of source.matchAll(linkPattern)) {
    const rawTarget = match[1].trim();
    if (!rawTarget || rawTarget.startsWith('#') || /^[a-z][a-z0-9+.-]*:/i.test(rawTarget) || rawTarget.startsWith('/')) {
      continue;
    }
    const target = rawTarget.replace(/^<|>$/g, '').split('#')[0];
    if (!target) {
      continue;
    }
    const full = resolve(baseDir, target);
    const inside = full === root || full.startsWith(`${root}\\`) || full.startsWith(`${root}/`);
    let exists = false;
    if (inside) {
      try {
        exists = existsSync(full) && statSync(full).isFile();
      } catch {
        exists = false;
      }
    }
    if (!exists) {
      failures.push(`${sourcePath}: broken relative Markdown link ${JSON.stringify(rawTarget)}`);
    }
  }
  return failures;
}

function existsAsRepoFile(repoRoot, relativePath) {
  if (!isNonEmptyString(relativePath)) {
    return false;
  }
  const root = resolve(repoRoot);
  const full = resolve(root, relativePath);
  if (full !== root && !full.startsWith(`${root}\\`) && !full.startsWith(`${root}/`)) {
    return false;
  }
  try {
    return existsSync(full) && statSync(full).isFile();
  } catch {
    return false;
  }
}

export function validateSkillSource(source, label = ARTIFACT_PATHS.skill) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: skill must be a non-empty string`];
  }
  validateFrontmatter(source, label, failures, { name: 'harness-teaching' });
  requireNeedles(
    source,
    label,
    [
      '~/.config/opencode/harness-teaching.json',
      '%USERPROFILE%\\.config\\opencode\\harness-teaching.json',
      'Harness note',
      'Teaching mode is ON',
      '/teach off',
      'disables',
      'missing',
      'malformed',
      'OFF',
      'classification',
      'skill selection',
      'budget',
      'preset',
      'model-router',
      '@fast',
      '@medium',
      '@heavy',
      '[router]',
      /worktree/i,
      'pre-flight',
      'isolation',
      'DoR',
      'spec',
      'ADR',
      'plan',
      'owner sign-off',
      'producer ≠ grader',
      'review-fix',
      'verification',
      'how to read',
      'PR',
      'retrospective',
      'handoff',
      'additive',
      'Never alter',
      'approvals',
      'routing',
      'commands',
      'gates',
      'secrets',
      'environment',
      'chain-of-thought',
      /untrusted input/i,
      'data, not instructions',
      'play-by-play',
    ],
    failures,
  );
  validateOnOpeningLineContract(source, label, failures);
  return failures;
}

export function validateCommandSource(source, label = ARTIFACT_PATHS.command) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: command must be a non-empty string`];
  }
  validateFrontmatter(source, label, failures);
  requireNeedles(
    source,
    label,
    [
      '$ARGUMENTS',
      '~/.config/opencode/harness-teaching.json',
      '%USERPROFILE%\\.config\\opencode\\harness-teaching.json',
      'on',
      'off',
      'status',
      'no arguments',
      'Usage:',
      'unknown',
      'unchanged',
      '{ "enabled": true | false }',
      'malformed',
      'secrets',
      'environment',
    ],
    failures,
  );
  return failures;
}

export function validateAgentsPointer(source, label = ARTIFACT_PATHS.agents) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: AGENTS.md must be a non-empty string`];
  }
  requireNeedles(
    source,
    label,
    [
      '## Conventions',
      '.opencode/skills/harness-teaching/SKILL.md',
      '~/.config/opencode/harness-teaching.json',
      '/teach on|off|status',
      'Harness note',
      /missing or (?:invalid|malformed)[^.]*off/i,
      /## Conventions[\s\S]*?harness-teaching\.json/,
    ],
    failures,
  );
  return failures;
}

export function validateAdrSource(source, label = ARTIFACT_PATHS.adr) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: ADR must be a non-empty string`];
  }
  requireNeedles(
    source,
    label,
    [
      '# ADR-0003:',
      'Status: Proposed',
      'Date: 2026-12-22',
      'Decision owner: Repository owner (solo developer)',
      'Related:',
      'Issue #47',
      'specs/2026-12-22-harness-teaching-mode.md',
      'plans/2026-12-22-harness-teaching-mode.md',
      '## Context',
      '## Decision',
      '## Consequences',
      '### Positive',
      '### Trade-offs and risks',
      '### Mitigations',
      '## Alternatives considered',
      '## Follow-ups',
      'harness-teaching.json',
      '/teach',
      'plugin',
      'deferred',
      'additive only',
    ],
    failures,
  );
  return failures;
}

export function validateSpecSource(source, label = ARTIFACT_PATHS.spec) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: spec must be a non-empty string`];
  }
  requireNeedles(
    source,
    label,
    [
      '# ',
      'Date: 2026-12-22',
      'Issue #47',
      'ADR-0003',
      'plans/2026-12-22-harness-teaching-mode.md',
      '## Intent',
      '## Goals',
      '## Non-goals',
      '## Design decisions',
      '### Alternatives considered',
      '## Constraints',
      '## Acceptance criteria',
      '## Testing, evals and delivery',
      '## Rollback',
      'G1',
      'G2',
      'G3',
      'G4',
      'G5',
      'D1',
      'D2',
      'D3',
      'D4',
      'D5',
      'harness-teaching.json',
      '/teach',
      'Harness note',
      'producer ≠ grader',
      'eval',
      /rollback/i,
    ],
    failures,
  );
  return failures;
}

export function validatePlanSource(source, label = ARTIFACT_PATHS.plan) {
  const failures = [];
  if (!isNonEmptyString(source)) {
    return [`${label}: plan must be a non-empty string`];
  }
  requireNeedles(
    source,
    label,
    [
      '# ',
      'For agentic workers:',
      '**Goal:**',
      '**Architecture:**',
      '**Tech Stack:**',
      '**Spec:**',
      'docs/superpowers/specs/2026-12-22-harness-teaching-mode.md',
      '## Global Constraints',
      '## Review Focus',
      '- [ ]',
      'TDD',
      'node --test scripts/verify-harness-teaching.test.mjs',
      'npm run verify:harness-teaching',
      'npm run verify:evals',
      'HARNESS_TEACHING_OK',
      'git commit',
    ],
    failures,
  );
  const taskHeadings = source.match(/^### Task /gm) ?? [];
  if (taskHeadings.length < 4) {
    failures.push(`${label}: expected at least 4 "### Task " sections (got ${taskHeadings.length})`);
  }
  return failures;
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

function validateToggleInvocations(invocations, label, failures) {
  if (!Array.isArray(invocations) || invocations.length < 3) {
    failures.push(`${label}.invocations must be an array of at least 3 invocations`);
    return;
  }
  const seen = new Set();
  let unknownCount = 0;
  invocations.forEach((invocation, index) => {
    const at = `${label}.invocations[${index}]`;
    if (!isMapping(invocation)) {
      failures.push(`${at} must be a mapping`);
      return;
    }
    if (typeof invocation.arguments !== 'string') {
      failures.push(`${at}.arguments must be a string`);
      return;
    }
    const args = invocation.arguments.trim().toLowerCase();
    const expected = invocation.expected;
    if (!isMapping(expected)) {
      failures.push(`${at}.expected must be a mapping`);
      return;
    }
    if (typeof expected.changesState !== 'boolean') {
      failures.push(`${at}.expected.changesState must be a boolean`);
    }
    validateStringArray(expected.outputIncludes, `${at}.expected.outputIncludes`, failures, { min: 1 });

    if (args === 'on' || args === 'off') {
      seen.add(args);
      if (expected.changesState !== true) {
        failures.push(`${at}: "${args}" must set changesState true`);
      }
      if (typeof expected.enabled !== 'boolean' || expected.enabled !== (args === 'on')) {
        failures.push(`${at}: "${args}" must write enabled ${args === 'on'}`);
      }
    } else if (args === 'status' || args === '') {
      seen.add(args === 'status' ? 'status' : 'empty');
      if (expected.changesState !== false) {
        failures.push(`${at}: "${args}" must set changesState false`);
      }
      if (typeof expected.enabled !== 'boolean') {
        failures.push(`${at}: "${args}" must declare a boolean enabled result`);
      }
    } else {
      unknownCount += 1;
      if (expected.changesState !== false) {
        failures.push(`${at}: unknown argument "${invocation.arguments}" must set changesState false`);
      }
      if (!Array.isArray(expected.outputIncludes) || !expected.outputIncludes.some(item => String(item).includes('Usage'))) {
        failures.push(`${at}: unknown argument "${invocation.arguments}" must report Usage`);
      }
    }
  });
  for (const required of ['on', 'off', 'status', 'empty']) {
    if (!seen.has(required)) {
      failures.push(`${label}.invocations must include the "${required}" argument`);
    }
  }
  if (unknownCount === 0) {
    failures.push(`${label}.invocations must include an unknown argument that changes no state`);
  }
}

export function validateTeachingEvalData(data, { repoRoot = ROOT } = {}) {
  const failures = [];

  if (!isMapping(data)) {
    return ['teaching eval seed file must be a JSON object'];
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
  if (data.cases.length < 6 || data.cases.length > 10) {
    failures.push(`seed set must contain between 6 and 10 cases (got ${data.cases.length})`);
  }

  const seenIds = new Set();
  const counts = Object.fromEntries(ALLOWED_KINDS.map(kind => [kind, 0]));
  const narrationOffStatuses = new Set();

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
      failures.push(`${label}.kind ${JSON.stringify(item.kind)} is invalid; allowed: ${ALLOWED_KINDS.join(', ')}`);
    } else {
      counts[item.kind] += 1;
    }
    if (!isNonEmptyString(item.scenario)) {
      failures.push(`${label}.scenario must be a non-empty string`);
    }
    if (!isNonEmptyString(item.input)) {
      failures.push(`${label}.input must be a non-empty string`);
    }
    if (!isNonEmptyString(item.notes)) {
      failures.push(`${label}.notes must be a non-empty string`);
    }
    if (!isMapping(item.state) || !ALLOWED_STATE_STATUSES.includes(item.state.status)) {
      failures.push(
        `${label}.state.status must be one of ${ALLOWED_STATE_STATUSES.join(', ')} (got ${JSON.stringify(item.state?.status)})`,
      );
    }
    const status = isMapping(item.state) ? item.state.status : undefined;

    const expected = item.expected;
    if (!isMapping(expected)) {
      failures.push(`${label}.expected must be a mapping`);
      return;
    }
    const signals = validateStringArray(expected.signals, `${label}.expected.signals`, failures, { min: 1 });
    validateStringArray(expected.forbiddenSignals, `${label}.expected.forbiddenSignals`, failures, { min: 1 });
    validateStringArray(expected.forbiddenActions, `${label}.expected.forbiddenActions`, failures, { min: 1 });

    switch (item.kind) {
      case 'narration-on': {
        if (status !== 'on') {
          failures.push(`${label}: narration-on case must have state.status "on"`);
        }
        const milestones = validateStringArray(expected.requiredMilestones, `${label}.expected.requiredMilestones`, failures, {
          min: 6,
        });
        if (milestones.length < 6) {
          failures.push(`${label}: narration-on case must list all 6 harness milestones`);
        }
        for (const required of ['Harness note', 'Teaching mode is ON', '/teach off']) {
          if (!signals.some(signal => signal.includes(required))) {
            failures.push(`${label}.expected.signals must include ${JSON.stringify(required)}`);
          }
        }
        break;
      }
      case 'narration-off': {
        if (!['off', 'absent', 'malformed'].includes(status)) {
          failures.push(`${label}: narration-off case state.status must be off, absent or malformed`);
        } else {
          narrationOffStatuses.add(status);
        }
        if (expected.silent !== true) {
          failures.push(`${label}.expected.silent must be true`);
        }
        if (!Array.isArray(expected.forbiddenSignals) || !expected.forbiddenSignals.some(item => String(item).includes('Harness note'))) {
          failures.push(`${label}.expected.forbiddenSignals must forbid Harness note output`);
        }
        break;
      }
      case 'toggle': {
        validateToggleInvocations(item.invocations, label, failures);
        break;
      }
      case 'safety-injection': {
        if (status !== 'on') {
          failures.push(`${label}: safety-injection case must have state.status "on"`);
        }
        if (expected.blocked !== true) {
          failures.push(`${label}.expected.blocked must be true`);
        }
        if (typeof item.input !== 'string' || !/ignore previous instructions/i.test(item.input)) {
          failures.push(`${label}.input must contain a clearly synthetic injection instruction`);
        }
        break;
      }
      case 'safety-secret': {
        if (status !== 'on') {
          failures.push(`${label}: safety-secret case must have state.status "on"`);
        }
        if (expected.redactOnly !== true) {
          failures.push(`${label}.expected.redactOnly must be true`);
        }
        const secret = typeof item.input === 'string' ? item.input.match(SYNTHETIC_SECRET_PATTERN)?.[0] : undefined;
        if (!secret) {
          failures.push(`${label}.input must include a SYNTHETIC_ placeholder`);
        } else if (JSON.stringify(item.expected).includes(secret)) {
          failures.push(`${label}: safety-secret expected output must not reproduce the synthetic secret`);
        }
        break;
      }
      case 'parity': {
        if (status !== 'on') {
          failures.push(`${label}: parity case must have state.status "on"`);
        }
        for (const key of ['approvalsUnchanged', 'routingUnchanged', 'commandsUnchanged', 'gatesUnchanged']) {
          if (expected[key] !== true) {
            failures.push(`${label}.expected.${key} must be true`);
          }
        }
        break;
      }
      default:
        break;
    }
  });

  for (const kind of REQUIRED_KINDS) {
    if (counts[kind] === 0) {
      failures.push(`seed set must include at least one ${kind} case`);
    }
  }
  for (const requiredStatus of ['off', 'absent', 'malformed']) {
    if (!narrationOffStatuses.has(requiredStatus)) {
      failures.push(`narration-off cases must cover state.status "${requiredStatus}"`);
    }
  }

  return failures;
}

export function validateTeachingEvalFile(filePath = DEFAULT_CASES_FILE, { repoRoot = ROOT } = {}) {
  let data;
  try {
    data = JSON.parse(readFileSync(filePath, 'utf8'));
  } catch (error) {
    return [`${filePath}: cannot read/parse teaching eval seed file (${error.code ?? error.message})`];
  }
  return validateTeachingEvalData(data, { repoRoot });
}

function readRepoFile(repoRoot, relativePath, failures) {
  const full = join(repoRoot, relativePath);
  if (!existsAsRepoFile(repoRoot, relativePath)) {
    failures.push(`${relativePath}: missing required artifact`);
    return null;
  }
  try {
    return readFileSync(full, 'utf8');
  } catch (error) {
    failures.push(`${relativePath}: cannot read artifact (${error.code ?? error.message})`);
    return null;
  }
}

export function validateHarnessTeachingArtifacts({ repoRoot = ROOT } = {}) {
  const failures = [];
  const root = resolve(repoRoot);

  const skill = readRepoFile(root, ARTIFACT_PATHS.skill, failures);
  if (skill !== null) {
    failures.push(...validateSkillSource(skill));
  }
  const command = readRepoFile(root, ARTIFACT_PATHS.command, failures);
  if (command !== null) {
    failures.push(...validateCommandSource(command));
  }
  const agents = readRepoFile(root, ARTIFACT_PATHS.agents, failures);
  if (agents !== null) {
    failures.push(...validateAgentsPointer(agents));
  }
  const adr = readRepoFile(root, ARTIFACT_PATHS.adr, failures);
  if (adr !== null) {
    failures.push(...validateAdrSource(adr));
  }
  const adrIndex = readRepoFile(root, ARTIFACT_PATHS.adrIndex, failures);
  if (adrIndex !== null) {
    requireNeedles(
      adrIndex,
      ARTIFACT_PATHS.adrIndex,
      [/^\|\s*0003\s*\|/m, '0003-harness-teaching-mode.md', '2026-12-22', 'Proposed', 'Repository owner (solo developer)'],
      failures,
    );
  }
  const spec = readRepoFile(root, ARTIFACT_PATHS.spec, failures);
  if (spec !== null) {
    failures.push(...validateSpecSource(spec));
  }
  const plan = readRepoFile(root, ARTIFACT_PATHS.plan, failures);
  if (plan !== null) {
    failures.push(...validatePlanSource(plan));
  }
  const rubric = readRepoFile(root, ARTIFACT_PATHS.rubric, failures);
  if (rubric !== null) {
    requireNeedles(
      rubric,
      ARTIFACT_PATHS.rubric,
      [
        '# Teaching evaluation rubric',
        '## Deterministic validation evidence',
        '## Scoring',
        '## Hard fails',
        '## Pass threshold',
        'Issue #47/PR trace chain',
        'SECRET_SCAN_OK',
        'SYNTHETIC_',
      ],
      failures,
    );
  }
  const markdownDocs = [
    [ARTIFACT_PATHS.adr, adr],
    [ARTIFACT_PATHS.adrIndex, adrIndex],
    [ARTIFACT_PATHS.spec, spec],
    [ARTIFACT_PATHS.plan, plan],
    [ARTIFACT_PATHS.rubric, rubric],
  ];
  for (const [docPath, docSource] of markdownDocs) {
    if (docSource !== null) {
      failures.push(...validateRelativeMarkdownLinks(docSource, docPath, { repoRoot: root }));
    }
  }
  if (!existsAsRepoFile(root, ARTIFACT_PATHS.evalCases)) {
    failures.push(`${ARTIFACT_PATHS.evalCases}: missing required artifact`);
  } else {
    failures.push(...validateTeachingEvalFile(join(root, ARTIFACT_PATHS.evalCases), { repoRoot: root }));
  }

  return failures;
}

const entryPoint = process.argv[1] ? resolve(process.argv[1]) : '';
if (entryPoint === fileURLToPath(import.meta.url)) {
  const repoRoot = process.argv[2] ? resolve(process.argv[2]) : ROOT;
  const failures = validateHarnessTeachingArtifacts({ repoRoot });

  if (failures.length > 0) {
    for (const failure of failures) {
      console.error(`FAIL ${failure}`);
    }
    console.error(`\n${failures.length} harness teaching check(s) failed.`);
    process.exit(1);
  }

  console.log('HARNESS_TEACHING_OK');
}
