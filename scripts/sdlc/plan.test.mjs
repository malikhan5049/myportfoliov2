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
