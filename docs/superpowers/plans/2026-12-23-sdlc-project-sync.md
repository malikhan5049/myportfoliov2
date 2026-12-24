# SDLC Issue Intake & Project Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add issue-first session intake and GitHub Projects tracking to the harness: a small owner-present script creates/updates issues and plan task sub-issues, routes them to umbrella + per-app projects, and the harness skills/docs drive the lifecycle with PR merge as the close trigger.

**Architecture:** One Node ESM CLI under `scripts/sdlc/` split into small pure modules (config/routing, markers/rendering/keys, plan parsing, GitHub client + field validation) and a thin CLI entry (`issue.mjs`) with `create`, `update`, and `plan-tasks`. A single `docs/agentic-sdlc/projects.yml` maps owner/umbrella/apps to project numbers. No manifests, no write-back, no tracked-file mutation; deterministic markers are the idempotency key. Templates/skills/AGENTS/approval matrix document and enforce the intake lanes and Approve-then-act session writes.

**Tech Stack:** Node 22 ESM (`.mjs`), built-in `node:test` + `node:assert/strict`, existing `yaml` 2.9.1, `gh` CLI auth token + global `fetch` against GitHub GraphQL/REST, existing Prettier 3.9.6.

**Spec:** `docs/superpowers/specs/2026-12-23-sdlc-project-sync-design.md`

## Global Constraints

- Never edit the main checkout or push to `main`; implement in the task worktree/branch, one task per commit cycle. No application (Java/React) code is touched.
- Node 22 (`.github/workflows/ci.yml` uses `node-version: 22`); ESM files use `.mjs`; tests use `node:test` and `node:assert/strict`; no new npm dependencies (`yaml` 2.9.1 and Prettier 3.9.6 already in root `devDependencies`).
- No network in tests; no stored tokens; local `gh` auth (`repo`, `project` scopes) only; no GitHub Actions write path.
- Prettier: singleQuote true, printWidth 140, tabWidth 2; root `package.json` sorted by `prettier-plugin-packagejson`; scripts must stay alphabetical.
- Issue marker format is exactly `<!-- sdlc-sync:v1 scope=<sorted comma scopes> id=<key> -->`; keys are deterministic and never derived from random values.
- App keys are exactly `gateway, blog, store, orders, payments, mfg`; `cross-cutting` is implicit and renders as `cross-cutting / docs / infra` in issue content; shell is `gateway` (disabled in config initially).
- Project fields required per enabled project: Status (Backlog, Ready, In progress, In review, Done), Priority (P0, P1, P2), Size (XS, S, M, L, XL), Estimate (number), Start date (date), Target date (date). Missing fields/options or a title mismatch fail before any write.
- Existing issues #52/#55–#73 are never edited or closed by the script; `backfill-umbrella` and roadmap manifests are not part of v1.
- Approval matrix rows for session writes use the existing **Approve-then-act** class; `ready-for-agents` stays owner-only.

## Review Focus

- **Retry after a partial create** (issue created, project add failed): rerunning `create` with the same `--key` must find the marked issue and converge instead of creating a duplicate — pinned in Task 3 (`findIssueByMarker`) and Task 4 (`resolveCreateOutcome`).
- **Fenced code in a plan** containing an example `### Task 99:` heading must not create a task issue — pinned in Task 2 (`parsePlanTasks` skips fenced blocks).
- **Multi-app scope with a disabled/pending app** (e.g. `mfg,blog`): route to enabled `mfg` + umbrella, report `blog` as skipped — pinned in Task 1 (`resolveTargets`).
- **Unmanaged issue with the same title but no marker**: `create` must not adopt it, and `plan-tasks` must ignore markerless sub-issues — pinned in Task 3 (`findIssueByMarker`) and Task 4 (`resolveCreateOutcome` / `matchTaskIssue`).
- **Project missing a field/option or title mismatch**: throw an actionable error before any issue/project write — pinned in Task 3 (`validateProject`).

---

### Task 1: Project config and scope routing

**Files:**

- Create: `docs/agentic-sdlc/projects.yml`
- Create: `scripts/sdlc/config.mjs`
- Create: `scripts/sdlc/config.test.mjs`

**Interfaces:**

- Consumes: existing `yaml` (`parseDocument`) dependency.
- Produces:
  - `APP_KEYS: readonly string[]` (`gateway, blog, store, orders, payments, mfg`)
  - `CONFIG_PATH = 'docs/agentic-sdlc/projects.yml'`
  - `validateProjectsConfig(config: object) -> string[]` (failure messages; empty means valid)
  - `loadProjectsConfig(repoRoot?: string) -> object` (throws `Error` with `FAIL`-style lines when invalid)
  - `parseScopes(value: string) -> string[]` (dedupes, preserves order, throws on empty/unknown scope)
  - `resolveTargets(config, scopes: string[]) -> { scopes: string[], projects: Array<{ scope: string, title: string, number: number }>, skipped: Array<{ scope: string, reason: 'disabled' | 'pending' }> }` — app projects in scope order, `umbrella` last exactly once; `cross-cutting` yields umbrella only; `enabled: true` + `project_number: null` is `pending`; `enabled: false` is `disabled`.

- [ ] **Step 1: Create the initial config file**

Write `docs/agentic-sdlc/projects.yml`:

```yaml
schema: 1
owner: malikhan5049
umbrella:
  title: myportfoliov2 — Portfolio
  project_number: null
  enabled: true
apps:
  mfg:
    title: "@malikhan5049's My Finance Guy"
    project_number: 3
    enabled: true
  gateway:
    title: myportfoliov2 — Shell
    project_number: null
    enabled: false
  blog: { enabled: false }
  store: { enabled: false }
  orders: { enabled: false }
  payments: { enabled: false }
```

- [ ] **Step 2: Write the failing tests**

Create `scripts/sdlc/config.test.mjs`:

```js
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { parse } from 'yaml';
import { CONFIG_PATH, loadProjectsConfig, parseScopes, resolveTargets, validateProjectsConfig } from './config.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const validConfig = () => parse(readFileSync(join(ROOT, CONFIG_PATH), 'utf8'));

test('repo config file is valid', () => {
  assert.deepEqual(validateProjectsConfig(validConfig()), []);
});

test('rejects bad schema, missing owner, unknown app key and enabled app without title', () => {
  const config = validConfig();
  assert.ok(validateProjectsConfig({ ...config, schema: 2 }).some(f => f.includes('schema')));
  assert.ok(validateProjectsConfig({ ...config, owner: '' }).some(f => f.includes('owner')));
  assert.ok(validateProjectsConfig({ ...config, apps: { ...config.apps, weird: { enabled: false } } }).some(f => f.includes('weird')));
  const broken = structuredClone(config);
  delete broken.apps.mfg.title;
  assert.ok(validateProjectsConfig(broken).some(f => f.includes('mfg') && f.includes('title')));
});

test('enabled umbrella with null number is a pending skip, not a validation failure', () => {
  const config = validConfig();
  assert.deepEqual(validateProjectsConfig(config), []);
  const targets = resolveTargets(config, ['mfg']);
  assert.deepEqual(targets.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(targets.skipped, [{ scope: 'umbrella', reason: 'pending' }]);
});

test('routes multi-app scope to enabled app projects + umbrella once, skipping disabled apps', () => {
  const config = validConfig();
  const targets = resolveTargets(config, ['mfg', 'gateway', 'blog']);
  assert.deepEqual(targets.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(targets.skipped, [
    { scope: 'gateway', reason: 'disabled' },
    { scope: 'blog', reason: 'disabled' },
    { scope: 'umbrella', reason: 'pending' },
  ]);
});

test('cross-cutting routes to umbrella only', () => {
  const config = { ...validConfig(), umbrella: { title: 'myportfoliov2 — Portfolio', project_number: 9, enabled: true } };
  const targets = resolveTargets(config, ['cross-cutting']);
  assert.deepEqual(targets.projects, [{ scope: 'umbrella', title: 'myportfoliov2 — Portfolio', number: 9 }]);
  assert.deepEqual(targets.skipped, []);
});

test('parseScopes accepts apps + cross-cutting and rejects unknown or empty', () => {
  assert.deepEqual(parseScopes('mfg, gateway,mfg'), ['mfg', 'gateway']);
  assert.deepEqual(parseScopes('cross-cutting'), ['cross-cutting']);
  assert.throws(() => parseScopes(''), /scope/i);
  assert.throws(() => parseScopes('unknown'), /unknown/i);
});
```

- [ ] **Step 3: Run the test to verify it fails**

Run: `node --test scripts/sdlc/config.test.mjs`
Expected: FAIL — cannot find module `./config.mjs`.

- [ ] **Step 4: Implement `scripts/sdlc/config.mjs`**

Implement the exported signatures above:

- Read YAML with `parseDocument`; treat parse errors as failures.
- Validate: `schema === 1`; non-empty string `owner`; `umbrella` mapping with boolean `enabled`, non-empty `title` when enabled, `project_number` null/absent or positive integer; `apps` mapping whose keys are all in `APP_KEYS`; each app mapping with boolean/absent `enabled`, non-empty `title` when enabled, project number rule same.
- `resolveTargets` adds app project targets in input scope order (only enabled + numbered), adds skipped entries for every disabled/pending scope in order, and appends umbrella target/skip once (after app entries) whenever at least one scope was provided. For `cross-cutting`, only umbrella is considered.
- `loadProjectsConfig(repoRoot = ROOT)` resolves `CONFIG_PATH` under repoRoot, throws `new Error(failures.join('\n'))` if invalid.

- [ ] **Step 5: Run tests to verify they pass**

Run: `node --test scripts/sdlc/config.test.mjs`
Expected: PASS (all tests).

- [ ] **Step 6: Commit**

```bash
git add docs/agentic-sdlc/projects.yml scripts/sdlc/config.mjs scripts/sdlc/config.test.mjs
git commit -m "feat(sdlc): add project config and scope routing"
```

---

### Task 2: Markers, keys, and plan task parsing

**Files:**

- Create: `scripts/sdlc/templates.mjs`
- Create: `scripts/sdlc/plan.mjs`
- Create: `scripts/sdlc/templates.test.mjs`
- Create: `scripts/sdlc/plan.test.mjs`

**Interfaces:**

- Consumes: nothing from Task 1 (pure string helpers).
- Produces:
  - `slugify(text: string) -> string` — lowercase, non-alphanumeric runs → `-`, trim `-`, max 60 chars.
  - `deriveKey(scopes: string[], title: string) -> string` — `${sortedScopes[0]}:${slugify(title)}`.
  - `syncMarker({ key: string, scopes: string[] }) -> string` — `<!-- sdlc-sync:v1 scope=${sortedScopes.join(',')} id=${key} -->`.
  - `parseMarker(body: string) -> { key: string, scopes: string[] } | null`.
  - `appendMarker(body: string, marker: string) -> string`.
  - `formatScopeForTemplate(scope: string) -> string` — `cross-cutting` → `cross-cutting / docs / infra`, otherwise unchanged.
  - `renderPlanTaskBody({ planPath: string, planTask: { n: number, title: string, anchor: string }, sliceNumber: number }) -> string` — includes `Parent slice: #<n>`, the plan reference (`Plan: <planPath> — Task <n>`) linking to the anchor `#<anchor>`, and a short note that the plan is the source of truth.
  - `parsePlanTasks(markdown: string) -> Array<{ n: number, title: string, heading: string, anchor: string }>` — only `### Task N: Title` headings outside fenced code blocks; throws on duplicate task numbers.
  - `githubHeadingAnchor(rawHeading: string) -> string` — strips leading `#`, lowercases, removes punctuation except spaces/hyphens, turns spaces into `-` (e.g. `Task 1: Schema hardening and anonymous-key persistence` → `task-1-schema-hardening-and-anonymous-key-persistence`).
  - `planSlug(planPath: string) -> string` — basename without `.md`.
  - `planTaskKey(planPath: string, n: number) -> string` — `${planSlug(planPath)}#task-${n}`.
  - `planTaskLink(planPath: string, planTask) -> string` — `${planPath}#${planTask.anchor}`.

- [ ] **Step 1: Write failing tests for markers/keys/rendering**

Create `scripts/sdlc/templates.test.mjs`:

```js
import assert from 'node:assert/strict';
import test from 'node:test';
import { appendMarker, deriveKey, formatScopeForTemplate, parseMarker, renderPlanTaskBody, slugify, syncMarker } from './templates.mjs';

test('slugify and deriveKey produce stable keys', () => {
  assert.equal(slugify('Add Calendar View!!'), 'add-calendar-view');
  assert.equal(deriveKey(['mfg', 'gateway'], 'Add calendar view'), 'gateway:add-calendar-view');
  assert.equal(deriveKey(['mfg'], 'Add calendar view'), 'mfg:add-calendar-view');
});

test('marker round-trips scopes sorted and key intact', () => {
  const marker = syncMarker({ key: 'mfg:add-calendar-view', scopes: ['mfg', 'gateway'] });
  assert.equal(marker, '<!-- sdlc-sync:v1 scope=gateway,mfg id=mfg:add-calendar-view -->');
  assert.deepEqual(parseMarker(`body\n\n${marker}\n`), { key: 'mfg:add-calendar-view', scopes: ['gateway', 'mfg'] });
  assert.equal(parseMarker('no marker here'), null);
  assert.equal(appendMarker('hello\n', marker), `hello\n\n${marker}`);
});

test('cross-cutting maps to feature-template label', () => {
  assert.equal(formatScopeForTemplate('cross-cutting'), 'cross-cutting / docs / infra');
  assert.equal(formatScopeForTemplate('mfg'), 'mfg');
});

test('plan task body links parent slice, plan and anchor', () => {
  const body = renderPlanTaskBody({
    planPath: 'docs/superpowers/plans/2026-12-24-mfg-calendar.md',
    planTask: { n: 2, title: 'Wire month view', anchor: 'task-2-wire-month-view' },
    sliceNumber: 69,
  });
  assert.match(body, /Parent slice: #69/);
  assert.match(body, /docs\/superpowers\/plans\/2026-12-24-mfg-calendar\.md#task-2-wire-month-view/);
  assert.match(body, /Task 2/);
  assert.match(body, /source of truth/i);
});
```

- [ ] **Step 2: Write failing tests for plan parsing**

Create `scripts/sdlc/plan.test.mjs`:

````js
import assert from 'node:assert/strict';
import test from 'node:test';
import { githubHeadingAnchor, parsePlanTasks, planSlug, planTaskKey, planTaskLink } from './plan.mjs';

test('parses Task headings and skips fenced code examples', () => {
  const markdown = [
    '## Plan',
    '### Task 1: Schema hardening',
    '```md',
    '### Task 99: Fenced example must be ignored',
    '```',
    '### Task 2: Identity resolution and allowlist',
    '### Not a task: ignore me',
  ].join('\n');
  const tasks = parsePlanTasks(markdown);
  assert.deepEqual(
    tasks.map(t => ({ n: t.n, title: t.title, heading: t.heading, anchor: t.anchor })),
    [
      { n: 1, title: 'Schema hardening', heading: '### Task 1: Schema hardening', anchor: 'task-1-schema-hardening' },
      {
        n: 2,
        title: 'Identity resolution and allowlist',
        heading: '### Task 2: Identity resolution and allowlist',
        anchor: 'task-2-identity-resolution-and-allowlist',
      },
    ],
  );
});

test('anchors, plan slugs, keys and links', () => {
  assert.equal(
    githubHeadingAnchor('### Task 1: Schema hardening and anonymous-key persistence'),
    'task-1-schema-hardening-and-anonymous-key-persistence',
  );
  const planPath = 'docs/superpowers/plans/2026-12-22-mfg-identity-ledger.md';
  assert.equal(planSlug(planPath), '2026-12-22-mfg-identity-ledger');
  assert.equal(planTaskKey(planPath, 3), '2026-12-22-mfg-identity-ledger#task-3');
  assert.equal(planTaskLink(planPath, { anchor: 'task-3-verify' }), `${planPath}#task-3-verify`);
  assert.throws(() => parsePlanTasks('### Task 1: A\n### Task 1: B'), /duplicate/i);
});
````

- [ ] **Step 3: Run tests to verify they fail**

Run: `node --test scripts/sdlc/templates.test.mjs scripts/sdlc/plan.test.mjs`
Expected: FAIL — cannot find modules `./templates.mjs` / `./plan.mjs`.

- [ ] **Step 4: Implement `templates.mjs` and `plan.mjs`**

Implement the interfaces above. `parsePlanTasks` toggles fenced state on lines starting with three backticks or tildes and matches `/^### Task (\d+): (.+)$/` only outside fences. `parseMarker` regex: `/<!-- sdlc-sync:v1 scope=([a-z,-]+) id=([A-Za-z0-9._:#-]+) -->/`. `appendMarker` trims trailing whitespace/newlines from the body and returns `${trimmed}\n\n${marker}`.

- [ ] **Step 5: Run tests to verify they pass**

Run: `node --test scripts/sdlc/templates.test.mjs scripts/sdlc/plan.test.mjs`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add scripts/sdlc/templates.mjs scripts/sdlc/plan.mjs scripts/sdlc/templates.test.mjs scripts/sdlc/plan.test.mjs
git commit -m "feat(sdlc): add issue markers, keys and plan task parsing"
```

---

### Task 3: GitHub client, project validation and marker lookup

**Files:**

- Create: `scripts/sdlc/github.mjs`
- Create: `scripts/sdlc/github.test.mjs`

**Interfaces:**

- Consumes: `parseMarker` from `templates.mjs` (Task 2).
- Produces:
  - `REQUIRED_PROJECT_FIELDS: { Status: { kind: 'singleSelect', options: ['Backlog','Ready','In progress','In review','Done'] }, Priority: { kind: 'singleSelect', options: ['P0','P1','P2'] }, Size: { kind: 'singleSelect', options: ['XS','S','M','L','XL'] }, Estimate: { kind: 'number' }, 'Start date': { kind: 'date' }, 'Target date': { kind: 'date' } }`
  - `validateProject({ id, title, fields }, { expectedTitle }) -> { id, title, fields: Record<string, { id, name, kind, optionsByLabel?: Record<string, string> }> }` — throws `Error` listing every failure when `title` !== expected title, a required field is missing, or a required option is missing. Expects `fields` array of GraphQL nodes `{ id, name, dataType?, options? }`; maps `dataType` `SINGLE_SELECT` / `NUMBER` / `DATE` (or node shape with `options` as singleSelect) to `kind`.
  - `fieldValue(field, value) -> { singleSelectOptionId: string } | { number: number } | { date: string }` — validates option label, finite number, or `YYYY-MM-DD` date; throws on invalid value.
  - `createGitHubClient({ token, fetchImpl = globalThis.fetch }) -> { graphql(query, variables), rest(method, path, body) }` — GraphQL POST `https://api.github.com/graphql`; REST `https://api.github.com${path}`; sends `Authorization: Bearer <token>`, `Content-Type: application/json`, `X-GitHub-Api-Version: 2022-11-28`; throws `Error` including GraphQL error messages or HTTP status/body.
  - `readGhAuth({ execImpl = execFileSync } = {}) -> { token: string, repo: string }` — `gh auth token` and `gh repo view --json nameWithOwner -q .nameWithOwner`.
  - `findIssueByMarker(issues, key) -> issue | null` — returns the issue whose `parseMarker(issue.body ?? '')?.key === key`; ignores unmarked issues even if title matches.
  - `parseIssueNode(node) -> { number, nodeId, title, body, state }` helper for REST/GraphQL issue payloads (used by CLI).

- [ ] **Step 1: Write failing tests**

Create `scripts/sdlc/github.test.mjs`:

```js
import assert from 'node:assert/strict';
import test from 'node:test';
import { fieldValue, findIssueByMarker, parseIssueNode, REQUIRED_PROJECT_FIELDS, validateProject } from './github.mjs';

const projectFields = [
  {
    id: 'f-status',
    name: 'Status',
    dataType: 'SINGLE_SELECT',
    options: ['Backlog', 'Ready', 'In progress', 'In review', 'Done'].map((name, i) => ({ id: `s${i}`, name })),
  },
  { id: 'f-priority', name: 'Priority', dataType: 'SINGLE_SELECT', options: ['P0', 'P1', 'P2'].map((name, i) => ({ id: `p${i}`, name })) },
  { id: 'f-size', name: 'Size', dataType: 'SINGLE_SELECT', options: ['XS', 'S', 'M', 'L', 'XL'].map((name, i) => ({ id: `z${i}`, name })) },
  { id: 'f-estimate', name: 'Estimate', dataType: 'NUMBER' },
  { id: 'f-start', name: 'Start date', dataType: 'DATE' },
  { id: 'f-target', name: 'Target date', dataType: 'DATE' },
];

test('validateProject accepts the expected field set and rejects title/field/option gaps', () => {
  const ok = validateProject({ id: 'PVT_1', title: 'MFG', fields: projectFields }, { expectedTitle: 'MFG' });
  assert.equal(ok.id, 'PVT_1');
  assert.equal(ok.fields.Status.optionsByLabel['In review'], 's3');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'Wrong', fields: projectFields }, { expectedTitle: 'MFG' }), /title/i);

  const missingField = projectFields.filter(f => f.name !== 'Target date');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'MFG', fields: missingField }, { expectedTitle: 'MFG' }), /Target date/);

  const missingOption = structuredClone(projectFields);
  missingOption[0].options = missingOption[0].options.filter(o => o.name !== 'In review');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'MFG', fields: missingOption }, { expectedTitle: 'MFG' }), /In review/);
});

test('fieldValue builds GraphQL value objects and rejects bad input', () => {
  const project = validateProject({ id: 'PVT_1', title: 'MFG', fields: projectFields }, { expectedTitle: 'MFG' });
  assert.deepEqual(fieldValue(project.fields.Status, 'In progress'), { singleSelectOptionId: 's2' });
  assert.deepEqual(fieldValue(project.fields.Estimate, 5), { number: 5 });
  assert.deepEqual(fieldValue(project.fields['Start date'], '2026-12-24'), { date: '2026-12-24' });
  assert.throws(() => fieldValue(project.fields.Status, 'Nope'), /option/i);
  assert.throws(() => fieldValue(project.fields.Estimate, 'five'), /number/i);
  assert.throws(() => fieldValue(project.fields['Start date'], '24-12-2026'), /date/i);
  assert.equal(Object.keys(REQUIRED_PROJECT_FIELDS).length, 6);
});

test('findIssueByMarker matches only the deterministic marker key, never an unmarked same-title issue', () => {
  const marked = { number: 41, title: 'Add view', body: 'Body\n\n<!-- sdlc-sync:v1 scope=mfg id=mfg:add-view -->' };
  const unmarked = { number: 7, title: 'Add view', body: 'Hand-written body' };
  assert.equal(findIssueByMarker([unmarked, marked], 'mfg:add-view'), marked);
  assert.equal(findIssueByMarker([unmarked], 'mfg:add-view'), null);
});

test('parseIssueNode normalizes REST issue payloads', () => {
  assert.deepEqual(parseIssueNode({ number: 41, node_id: 'I_41', title: 'T', body: 'B', state: 'open' }), {
    number: 41,
    nodeId: 'I_41',
    title: 'T',
    body: 'B',
    state: 'open',
  });
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `node --test scripts/sdlc/github.test.mjs`
Expected: FAIL — cannot find module `./github.mjs`.

- [ ] **Step 3: Implement `scripts/sdlc/github.mjs`**

Implement the signatures above. `validateProject` derives `kind`: `dataType === 'NUMBER'` → number, `DATE` → date, fields with `options` → singleSelect. Normalize title comparison with trimmed exact match. Errors list `FAIL ...` lines. `graphql` interprets `{ errors: [...] }` and throws joined messages; `rest` throws on non-2xx with status + response text.

- [ ] **Step 4: Run the test to verify it passes**

Run: `node --test scripts/sdlc/github.test.mjs`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add scripts/sdlc/github.mjs scripts/sdlc/github.test.mjs
git commit -m "feat(sdlc): add GitHub client and project field checks"
```

---

### Task 4: CLI `issue.mjs` with create, update and plan-tasks

**Files:**

- Create: `scripts/sdlc/issue.mjs`
- Create: `scripts/sdlc/issue.test.mjs`
- Modify: `package.json` (add `test:sdlc` script, alphabetical)
- Modify: `.github/workflows/ci.yml` (add `npm run test:sdlc` step in `validate` job)

**Interfaces:**

- Consumes: `loadProjectsConfig`, `parseScopes`, `resolveTargets` (Task 1); `appendMarker`, `parseMarker`, `deriveKey`, `syncMarker`, `renderPlanTaskBody` (Task 2); `createGitHubClient`, `readGhAuth`, `validateProject`, `fieldValue`, `findIssueByMarker`, `parseIssueNode` (Task 3); `parsePlanTasks`, `planTaskKey`, `planTaskLink` (Task 2).
- Produces:
  - CLI `node scripts/sdlc/issue.mjs create|update|plan-tasks ...` with global flags `--config <path>`, `--dry-run`, `--json`.
  - `parseArgs(argv: string[]) -> { command: 'create'|'update'|'plan-tasks', options: object }` — kebab flags map to camelCase option keys (e.g. `--dry-run` → `dryRun`, `--body-file` → `bodyFile`, `--append-link` → `appendLink`), repeatable flags (`--assignee`, `--append-link`) become arrays; supports repeated flags; throws clear errors on unknown command/flag or missing required values (`update` requires `--issue`).
  - `resolveCreateOutcome({ existing }) -> { mode: 'update', issueNumber: number } | { mode: 'create' }` — existing must be the marked issue returned by `findIssueByMarker`; `null` → create.
  - `matchTaskIssue(subIssues, key) -> issue | null` — matches task sub-issues by marker key only (ignores markerless manual sub-issues).
  - Create flags: `--scope <app|cross-cutting|comma-list>`, `--template feature|task`, `--title <text>`, `--body-file <path|->`, `--key <key>` (optional; derived and reported when omitted), `--assignee <login>` (repeatable), optional `--status`, `--priority`, `--size`, `--estimate`, `--start`, `--target`.
  - Update flags: `--issue <number>` (required), optional `--title`, `--body-file`, `--append-link <line>` (repeatable; appends as `- <line>` if absent), `--comment <text>`, `--status`, `--priority`, `--size`, `--estimate`, `--start`, `--target`, `--assignee` (repeatable), `--state <open|closed>`, `--state-reason <completed|not_planned>`.
  - `plan-tasks` flags: `--slice <number>`, `--plan <repo-relative path>`, optional `--status <status>` (default `Backlog`).
  - Marker/library behavior: `create` appends marker with derived/explicit key; resolves config targets; real run calls `findIssueByMarker` over all repo issues (paginated REST `/repos/{repo}/issues?state=all&per_page=100&page=N`) before creating; creates via REST `POST /repos/{repo}/issues` (title, body, assignees when passed), adds to each target project via GraphQL `addProjectV2ItemById`, sets field values via `updateProjectV2ItemFieldValue`; `update` fetches issue, applies title/body/marker-preserving edits (body replace must keep/append existing marker; `--append-link` appends `- <line>` only if absent), sets issue state/reason/assignees via REST `PATCH /repos/{repo}/issues/{n}`, adds comment via REST, updates project field values on every configured project where the issue is an item (GraphQL `projectV2.items` scan); `plan-tasks` fetches slice issue, requires its marker (scopes from marker), fetches sub-issues via GraphQL `issue(number){ subIssues(first:100){ nodes{ id number title body } } }`, parses the plan, creates missing task issues (`Task <n>: <title>`, body from `renderPlanTaskBody` + marker with key `planTaskKey`), updates changed ones, links via GraphQL `addSubIssue`, adds to target projects per slice scopes, sets Status default `Backlog`. Dry-run behavior: `create --dry-run` needs no network/token (local validation/render only); `update --dry-run` and `plan-tasks --dry-run` may perform read-only GitHub calls to compute the action list but must perform no writes; all dry-runs print the action list/JSON and exit 0. JSON output includes `{ command, key, body?, issue?, number, url?, created?, projects, skipped, tasks?, actions }` as applicable; non-JSON prints the issue URL(s).

- [ ] **Step 1: Write failing tests**

Create `scripts/sdlc/issue.test.mjs`:

```js
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { matchTaskIssue, parseArgs, resolveCreateOutcome } from './issue.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');

test('parseArgs parses commands, repeated flags and rejects unknown input', () => {
  const parsed = parseArgs([
    'create',
    '--scope',
    'mfg,gateway',
    '--template',
    'task',
    '--title',
    'Fix login',
    '--body-file',
    '-',
    '--assignee',
    'alice',
    '--assignee',
    'bob',
    '--dry-run',
    '--json',
  ]);
  assert.equal(parsed.command, 'create');
  assert.equal(parsed.options.scope, 'mfg,gateway');
  assert.deepEqual(parsed.options.assignee, ['alice', 'bob']);
  assert.equal(parsed.options.dryRun, true);
  assert.throws(() => parseArgs(['nope']), /command/i);
  assert.throws(() => parseArgs(['update']), /issue/i);
});

test('resolveCreateOutcome converges on a marked existing issue instead of duplicating', () => {
  assert.deepEqual(resolveCreateOutcome({ existing: { number: 41 } }), { mode: 'update', issueNumber: 41 });
  assert.deepEqual(resolveCreateOutcome({ existing: null }), { mode: 'create' });
});

test('matchTaskIssue matches only marked task sub-issues', () => {
  const key = '2026-12-24-plan#task-1';
  const marked = { number: 50, body: 'Task\n\n<!-- sdlc-sync:v1 scope=mfg id=2026-12-24-plan#task-1 -->' };
  const manual = { number: 51, body: 'Manually filed task' };
  assert.equal(matchTaskIssue([manual, marked], key), marked);
  assert.equal(matchTaskIssue([manual], key), null);
});

test('create --dry-run works without gh auth and reports key, marker, targets and skipped scopes', () => {
  const output = execFileSync(
    process.execPath,
    [
      resolve(ROOT, 'scripts/sdlc/issue.mjs'),
      'create',
      '--scope',
      'mfg,gateway',
      '--template',
      'task',
      '--title',
      'Add calendar view',
      '--key',
      'mfg:add-calendar-view',
      '--body-file',
      '-',
      '--dry-run',
      '--json',
    ],
    { cwd: ROOT, encoding: 'utf8', input: '## What and why\nCalendar view.\n' },
  );
  const result = JSON.parse(output);
  assert.equal(result.dryRun, true);
  assert.equal(result.key, 'mfg:add-calendar-view');
  assert.match(result.body, /<!-- sdlc-sync:v1 scope=gateway,mfg id=mfg:add-calendar-view -->/);
  assert.deepEqual(result.projects, [{ scope: 'mfg', title: "@malikhan5049's My Finance Guy", number: 3 }]);
  assert.deepEqual(result.skipped, [
    { scope: 'gateway', reason: 'disabled' },
    { scope: 'umbrella', reason: 'pending' },
  ]);
});
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `node --test scripts/sdlc/issue.test.mjs`
Expected: FAIL — cannot find module `./issue.mjs`.

- [ ] **Step 3: Implement `scripts/sdlc/issue.mjs`**

Implement the CLI and helpers above; keep pure parsing/planning functions exported for tests. Use `readline`/`readFileSync(0)` for `--body-file -`. Validate status string against `REQUIRED_PROJECT_FIELDS.Status.options`; validate priority/size against their option lists; validate dates `YYYY-MM-DD`. Resolve projects via `readGhAuth()` + GraphQL project query (`user(login: owner){ projectV2(number:n){ id title fields(first:50){ nodes{ ... on ProjectV2Field { id name dataType } ... on ProjectV2SingleSelectField { id name options { id name } } } } } }`), then `validateProject` with configured title; discover existing project item ids via project items pagination (`items(first:100)` `content{ ... on Issue { number } }`). Include `state_reason` only when closing. Keep CLI entrypoint guarded like existing scripts (`resolve(process.argv[1]) === fileURLToPath(import.meta.url)`); print `FAIL ...` to stderr and exit 1 on errors.

- [ ] **Step 4: Wire tests into package.json and CI**

Add root `package.json` script (alphabetical next to existing `test` scripts):
`"test:sdlc": "node --test scripts/sdlc/config.test.mjs scripts/sdlc/templates.test.mjs scripts/sdlc/plan.test.mjs scripts/sdlc/github.test.mjs scripts/sdlc/issue.test.mjs"`
In `.github/workflows/ci.yml` `validate` job after the existing `node --test ...` step add:

```yaml
- name: Test SDLC intake script
  run: npm run test:sdlc
```

- [ ] **Step 5: Run tests and format check**

Run: `npm run test:sdlc && npm run prettier:check`
Expected: all tests pass; prettier check passes (if formatting fails, run `npx prettier --write scripts/sdlc package.json .github/workflows/ci.yml` and re-run).

- [ ] **Step 6: Commit**

```bash
git add scripts/sdlc/issue.mjs scripts/sdlc/issue.test.mjs package.json .github/workflows/ci.yml
git commit -m "feat(sdlc): add issue CLI for create, update and plan tasks"
```

---

### Task 5: Compact task template, PR closing keyword, and operating guide

**Files:**

- Create: `.github/ISSUE_TEMPLATE/task.yml`
- Modify: `.github/PULL_REQUEST_TEMPLATE.md:7` (Issue root line)
- Create: `docs/agentic-sdlc/projects.md`

**Interfaces:**

- Consumes: `verify-issue-templates.mjs` generic YAML form validator (feature.yml required ids only apply to feature.yml).
- Produces: `task.yml` fields (ids): `task-type` (dropdown, required, options `Bug fix`, `Chore / small change`), `what-and-why` (textarea, required), `affected-apps` (dropdown multiple, required, same 7 options as `feature.yml`), `acceptance-criteria` (textarea, required), `risk-security-flags` (dropdown multiple, required, same 5 options as `feature.yml`), `repro-evidence` (textarea, optional), `constraints-assumptions` (textarea, optional); markdown warning banner matching `feature.yml` intent (untrusted data/no secrets; owner-only/Approve-then-act note).

- [ ] **Step 1: Add `.github/ISSUE_TEMPLATE/task.yml`**

Create the compact form with the fields above (`name: Task / bug fix`, clear description, a markdown banner warning that issue text is untrusted data and must not contain secrets/tokens/passwords/card data, and that session issue writes are Approve-then-act while the owner is present). Copy the affected-app and risk-flag options verbatim from `feature.yml`.

- [ ] **Step 2: Update PR template closure line**

In `.github/PULL_REQUEST_TEMPLATE.md`, change line 7 to:

```md
- **Issue root:** `Closes #<issue>` — DoR sign-off + `ready-for-agents` confirmed (or owner-present session intake recorded); merging this PR closes the issue (final PR of a multi-PR slice also includes `Closes #<slice>`).
```

- [ ] **Step 3: Write `docs/agentic-sdlc/projects.md`**

Short guide with status/date/source-spec preamble (`Status: Draft for approval`, `Date: 2026-12-23`, source spec `docs/superpowers/specs/2026-12-23-sdlc-project-sync-design.md`) and sections:

- Project structure (umbrella, shell=`gateway` disabled, app projects, cross-cutting → umbrella only; multi-app slices go to every enabled affected app project + umbrella)
- Bootstrap checklist (create project manually; fields/options table: Status, Priority, Size, Estimate, Start date, Target date with exact options; views Board by Status, Roadmap by Start/Target date, Table with Parent issue/Sub-issues progress/Priority/Size/Assignees; enable built-in "closed → Done" workflow; add `project_number`/`title`/`enabled` to `projects.yml`)
- Config reference (`docs/agentic-sdlc/projects.yml` schema, pending warning rule, title check)
- Session intake lanes (info-only → no issue; compact task/bug default; substantial/risk flags → feature interview + Superpowers; escalation rule)
- Lifecycle (Backlog → Ready → In progress → In review → Done; PR merge `Closes #N`; open PR at session end stays In review)
- Script reference (`node scripts/sdlc/issue.mjs create|update|plan-tasks` with the Task 4 flags and one example each; dry-run default guidance; Approve-then-act owner present)
- Adding a new service (create project from checklist, edit config, no code changes)
- Backfill existing MFG issues to umbrella via Project UI (#55–#62, #69–#73 at least; #63–#68/#52 optional; existing issues stay unmanaged)
- Troubleshooting (missing field/option, title mismatch, `gh auth` scopes `repo` + `project`, deterministic key retries)

- [ ] **Step 4: Verify template and formatting**

Run: `node scripts/verify-issue-templates.mjs && npx prettier --check .github/ISSUE_TEMPLATE/task.yml .github/PULL_REQUEST_TEMPLATE.md docs/agentic-sdlc/projects.md`
Expected: `ISSUE_TEMPLATES_OK` and Prettier check passes (format with `npx prettier --write ...` if needed).

- [ ] **Step 5: Commit**

```bash
git add .github/ISSUE_TEMPLATE/task.yml .github/PULL_REQUEST_TEMPLATE.md docs/agentic-sdlc/projects.md
git commit -m "docs(sdlc): add task template, PR closing keyword and project guide"
```

---

### Task 6: Harness integration — intake skill, AGENTS rule, approval matrix, skill pointers

**Files:**

- Create: `.opencode/skills/sdlc-intake/SKILL.md`
- Modify: `AGENTS.md` (new `## Session intake` section)
- Modify: `docs/agentic-sdlc/approval-matrix.md` (add Approve-then-act rows)
- Modify: `.opencode/skills/sdlc-triage/SKILL.md`, `.opencode/skills/sdlc-design/SKILL.md`, `.opencode/skills/sdlc-develop/SKILL.md`, `.opencode/skills/sdlc-review/SKILL.md` (one-line pointers)

**Interfaces:**

- Consumes: script contract from Task 4 and templates/docs from Task 5.
- Produces: skill front-matter `name: sdlc-intake` + trigger description; AGENTS rule; matrix rows; pointer lines.

- [ ] **Step 1: Create `.opencode/skills/sdlc-intake/SKILL.md`**

Front matter format matching existing skills (`---` / `name: sdlc-intake` / single-line `description:` / `---`). Body sections:

- **When to use**: at the start of every request in a session, before any implementation/planning.
- **Classification**: info-only (question/explanation/lookup/read-only investigation/status check → no issue) vs repo change (→ issue). Repo change lane: compact task/bug by default (bounded, no design choice, no risk flag, one short session); substantial feature/planning if new behaviour/capability, architecture/design choice, uncertain scope, multi-app/multi-session, or any risk flag (`auth/identity`, `secrets/config/infra`, `database migration`, `module federation/UI`). Borderline defaults compact; owner can override; mid-task growth → stop, upgrade issue, run full intake.
- **Intake questions**: substantial = all required `feature.yml` questions before Superpowers; compact = prefill from request and ask only missing (what/why, acceptance, affected app, type bug/chore, repro/evidence for bugs, risk flags). Skill must state that answers are recorded in the issue body and then handed to Superpowers; issue is created as soon as classified as repo change (title + skeleton, Status Backlog), updated as answers arrive, then Status Ready.
- **Script workflow**: exact commands using `node scripts/sdlc/issue.mjs` — `create` with `--scope/--template/--title/--body-file/--key/--assignee` and optional fields; `update --issue <n> --status ... --append-link ... [--comment ...]`; `plan-tasks --slice <n> --plan <path>` for substantial plans. Always read the printed URL/number and report it; use `--dry-run` when validating input; never store tokens.
- **Lifecycle**: Backlog → Ready → In progress → In review → Done; short milestone comment at spec/plan handoff and PR open; doc/PR links appended; optional fields filled when known (never blocking); plan-tasks creates task sub-issues (idempotent marker keys; checkboxes never close issues).
- **Closure**: PR body uses `Closes #<issue>`; task PRs close task issues; final PR of multi-PR slice includes `Closes #<slice>`; session ending with open PR leaves In review; unmerged closed PR leaves issue open/backlog; no-PR completion closed only on explicit owner confirmation (`update --issue N --status Done --state closed --state-reason completed`, or `--state-reason not_planned` for abandoned).
- **Approval boundary**: session writes are Approve-then-act — only while the owner is present and after their answers/confirmation; log issue URL(s) in the session; detached/autonomous runs must not create/edit/close issues; `ready-for-agents` remains owner-only.

- [ ] **Step 2: Add `## Session intake` to root `AGENTS.md`**

Insert a concise section (near `## Clarifying questions` / before `## Superpowers prereq list`) stating: every request is classified via the `sdlc-intake` skill before work; info-only requests create no issue; every repo change creates a GitHub issue (compact `task.yml` by default; `feature.yml` full required questions for substantial/risk-flagged work) and records the issue URL in the session; status is updated via `node scripts/sdlc/issue.mjs` while the owner is present (Approve-then-act); PRs close issues with `Closes #N`; see `.opencode/skills/sdlc-intake/SKILL.md` and `docs/agentic-sdlc/projects.md`. Keep it short (one paragraph plus 3–5 bullets).

- [ ] **Step 3: Add approval-matrix rows**

In `docs/agentic-sdlc/approval-matrix.md` matrix table, add under the Approve-then-act cluster (before DB migration row) using existing column format and legend semantics:

- `Create, edit, update, or close session Issues via scripts/sdlc/issue.mjs | Approve-then-act | Owner approval required (recorded in the Issue body/comments) | Only while the owner is present in the session; the owner's intake answers/confirmations are the recorded approval; log the issue URL; never in detached/autonomous runs.`
- `Run plan-tasks / update project fields via scripts/sdlc/issue.mjs | Approve-then-act | Owner approval required (recorded in the Issue body/comments) | Same session-presence rule; project fields limited to Status + optional Priority/Size/Estimate/Start/Target; assignees via issue edit.`
- `Create or configure GitHub projects, fields, views and workflows | Forbidden | Owner-only | Manual bootstrap per docs/agentic-sdlc/projects.md.`

Keep `ready-for-agents` / existing owner-only issue rows unchanged; session rows are an explicit Approve-then-act path for owner-present work.

- [ ] **Step 4: Add one-line pointers in the four SDLC skills**

- `sdlc-triage`: under `## Required reading order` add: `For session issue intake and lifecycle, see \`.opencode/skills/sdlc-intake/SKILL.md\`; this skill remains read-only.`
- `sdlc-design`: under `## Required reading order` add pointer to `sdlc-intake` and: record spec/ADR/plan links and status updates on the session issue via `node scripts/sdlc/issue.mjs update` (Approve-then-act, owner present).
- `sdlc-develop`: under `## Entry gate` / workflow add: move session issue to In progress/In review via `scripts/sdlc/issue.mjs update`; run `plan-tasks` when a plan with `### Task N:` exists; PR body uses `Closes #<issue>`.
- `sdlc-review`: under `## Required inputs` add: verify the session issue marker/links/status match the plan/PR evidence; review remains read-only.

- [ ] **Step 5: Verify harness gates and formatting**

Run: `npm run verify:evals && npm run prettier:check`
Expected: both pass (run `npx prettier --write AGENTS.md docs/agentic-sdlc/approval-matrix.md .opencode/skills/sdlc-intake/SKILL.md .opencode/skills/sdlc-triage/SKILL.md .opencode/skills/sdlc-design/SKILL.md .opencode/skills/sdlc-develop/SKILL.md .opencode/skills/sdlc-review/SKILL.md` first if needed).

- [ ] **Step 6: Commit**

```bash
git add .opencode/skills/sdlc-intake/SKILL.md AGENTS.md docs/agentic-sdlc/approval-matrix.md .opencode/skills/sdlc-triage/SKILL.md .opencode/skills/sdlc-design/SKILL.md .opencode/skills/sdlc-develop/SKILL.md .opencode/skills/sdlc-review/SKILL.md
git commit -m "feat(sdlc): wire session issue intake into harness"
```

---

### Task 7: Owner rollout and live acceptance

**Files:**

- Modify: `docs/agentic-sdlc/projects.yml` (set `umbrella.project_number` once the owner creates the project)

**Interfaces:**

- Consumes: everything from Tasks 1–6; owner's live `gh` auth with `repo` + `project` scopes.
- Produces: live umbrella project configured and smoke-verified; existing MFG items visible on the umbrella.

- [ ] **Step 1: Owner creates the umbrella project (manual, one-time)**

Using `docs/agentic-sdlc/projects.md` bootstrap checklist: create a private user-level project (suggested title `myportfoliov2 — Portfolio`), add the six fields/options, Board/Roadmap/Table views, and enable the built-in closed→Done workflow. Owner adds existing MFG items #55–#62 and #69–#73 (optionally #63–#68, #52) to the umbrella via Project UI.

- [ ] **Step 2: Set the umbrella project number**

Update `umbrella.project_number` in `docs/agentic-sdlc/projects.yml` to the created project number, then run `npm run test:sdlc` (config validation still passes; pending skip disappears). Commit with `docs(sdlc): set umbrella project number`.

- [ ] **Step 3: Dry-run smoke (no writes)**

Run:
`node scripts/sdlc/issue.mjs create --scope mfg --template task --title "SDLC sync smoke test" --key mfg:sdlc-sync-smoke --body-file - --dry-run --json`
with body `## What and why\nSmoke test.\n`.
Expected: `dryRun: true`, key `mfg:sdlc-sync-smoke`, marker present, projects include `mfg` (#3) and `umbrella` (new number), skipped empty.

- [ ] **Step 4: Live smoke (owner-present Approve-then-act)**

Owner runs the same command without `--dry-run`; expected: issue created and appears on both MFG project and umbrella with Status Backlog; rerun the same command → JSON shows existing issue updated (`created: false`), no duplicate. Then owner runs `node scripts/sdlc/issue.mjs update --issue <n> --status "In progress" --append-link "Smoke spec: docs/superpowers/specs/2026-12-23-sdlc-project-sync-design.md"`; verify Status changed on both projects and link appended; open/merge a PR with `Closes #<n>` → issue closes and projects show Done; confirm existing issues #52/#55–#73 are unchanged (except those owner manually added to umbrella).

- [ ] **Step 5: Record acceptance result**

Confirm `npm run test:sdlc`, `npm run verify:issue-templates`, `npm run verify:evals`, and `npm run prettier:check` all pass on the branch; include actual outputs in the PR verification evidence (no implementation commit for this task unless the config number changed).
