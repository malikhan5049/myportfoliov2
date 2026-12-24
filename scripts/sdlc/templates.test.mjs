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
