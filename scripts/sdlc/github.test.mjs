import assert from 'node:assert/strict';
import test from 'node:test';
import {
  fieldValue,
  findIssueByMarker,
  parseIssueNode,
  REQUIRED_PROJECT_FIELDS,
  validateProject,
} from './github.mjs';

const projectFields = [
  { id: 'f-status', name: 'Status', dataType: 'SINGLE_SELECT', options: ['Backlog', 'Ready', 'In progress', 'In review', 'Done'].map((name, i) => ({ id: `s${i}`, name })) },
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
