import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  appendLinkToBody,
  matchTaskIssue,
  parseArgs,
  planTaskProjectSync,
  resolveBodyFileUpdate,
  resolveCreateOutcome,
  resolveUpdateFieldValues,
} from './issue.mjs';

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

test('planTaskProjectSync adds missing project items and preserves existing status unless --status is explicit', () => {
  assert.deepEqual(planTaskProjectSync({ hasItem: false, explicitStatus: false, status: 'Backlog' }), {
    addItem: true,
    fields: { Status: 'Backlog' },
  });
  assert.deepEqual(planTaskProjectSync({ hasItem: true, explicitStatus: false, status: 'Backlog' }), {
    addItem: false,
    fields: {},
  });
  assert.deepEqual(planTaskProjectSync({ hasItem: true, explicitStatus: true, status: 'In Progress' }), {
    addItem: false,
    fields: { Status: 'In Progress' },
  });
});

test('resolveUpdateFieldValues defaults project Status to Done when closing without --status', () => {
  assert.deepEqual(resolveUpdateFieldValues({ state: 'closed' }), { Status: 'Done' });
  assert.deepEqual(resolveUpdateFieldValues({ state: 'closed', status: 'In review' }), { Status: 'In review' });
  assert.deepEqual(resolveUpdateFieldValues({ state: 'open' }), {});
  assert.deepEqual(resolveUpdateFieldValues({}), {});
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

test('appendLinkToBody inserts the link before the marker and preserves content after it', () => {
  const body = '## Notes\n\nSlice body.\n\n<!-- sdlc-sync:v1 scope=mfg id=mfg:slice -->\n\nOwner notes after marker.';
  assert.equal(
    appendLinkToBody(body, 'PR #77'),
    '## Notes\n\nSlice body.\n\n- PR #77\n\n<!-- sdlc-sync:v1 scope=mfg id=mfg:slice -->\n\nOwner notes after marker.',
  );
});

test('body-file update strips supplied markers and appends the authoritative issue marker', () => {
  const existingMarker = { key: 'mfg:slice', scopes: ['gateway', 'mfg'] };
  const supplied = 'Updated body\n\n<!-- sdlc-sync:v1 scope=mfg id=stale-key -->\n\n<!-- sdlc-sync:v1 scope=mfg id=mfg:slice -->\n';
  assert.equal(resolveBodyFileUpdate(supplied, existingMarker), 'Updated body\n\n<!-- sdlc-sync:v1 scope=gateway,mfg id=mfg:slice -->');
});

test('body-file update strips supplied markers from unmanaged issues without fabricating one', () => {
  const supplied = 'Owner edited body\n\n<!-- sdlc-sync:v1 scope=mfg id=foreign -->';
  assert.equal(resolveBodyFileUpdate(supplied, null), 'Owner edited body');
});
