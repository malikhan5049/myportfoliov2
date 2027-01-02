import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseRankingTable, rankOf, selectWinner, effectiveRank } from './rank.mjs';

const rows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| deepseek-v4.1-flash | 50 | 0 | 0 |
| glm-5.3 | 80 | 1 | 1 |
| kimi-k3 | 90 | 1 | 1 |`);

const model = (id, inUsd, outUsd, extra = {}) => ({
  provider: 'opencode-go',
  id,
  configId: `opencode-go/${id}`,
  inUsd,
  outUsd,
  blendUsd: Math.round((0.25 * inUsd + 0.75 * outUsd) * 1e6) / 1e6,
  context: 128000,
  tools: true,
  modalities: ['text'],
  ...extra,
});

test('parses the ranking table and default-ranks unknown ids as -1', () => {
  assert.equal(rankOf(rows, 'glm-5.3'), 80);
  assert.equal(rankOf(rows, 'who-is-this'), -1);
});

test('picks the highest-ranked model under the ceiling', () => {
  const models = [model('deepseek-v4.1-flash', 0.3, 1.2), model('glm-5.3', 0.56, 1.76)];
  const out = selectWinner({
    models,
    baseline: models[0],
    pct: 50,
    focus: 'general',
    rows,
  });
  assert.equal(out.winner.id, 'glm-5.3');
});

test('returns rungs instead of a placebo when nothing beats the baseline in budget', () => {
  const models = [model('deepseek-v4.1-flash', 0.12, 0.48), model('glm-5.3', 0.56, 1.76)];
  const out = selectWinner({ models, baseline: models[0], pct: 30, focus: 'general', rows });
  assert.equal(out.winner, undefined);
  assert.equal(out.rungs.length, 1);
  assert.equal(out.rungs[0].model.id, 'glm-5.3');
  assert.ok(out.rungs[0].deltaPct > 200);
});

test('never selects a model ranked at or below the baseline', () => {
  const models = [model('glm-5.3', 0.56, 1.76), model('deepseek-v4.1-flash', 0.3, 1.2)];
  const out = selectWinner({ models, baseline: models[0], pct: 50, focus: 'general', rows });
  assert.equal(out.winner, undefined);
});

test('excludes models with too little context or no tool support', () => {
  const filterRows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| base | 50 | 0 | 0 |
| tiny | 90 | 0 | 0 |
| notools | 90 | 0 | 0 |`);
  const models = [model('base', 0.1, 0.1), model('tiny', 0.1, 0.1, { context: 4000 }), model('notools', 0.1, 0.1, { tools: false })];
  const out = selectWinner({ models, baseline: models[0], pct: 50, focus: 'general', rows: filterRows });
  assert.equal(out.winner, undefined);
  assert.equal(out.rungs.length, 0);
});

test('ui focus credits image input when ranks tie', () => {
  const tieRows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| base | 50 | 0 | 0 |
| vision | 50 | 0 | 0 |
| novision | 50 | 0 | 0 |`);
  const models = [model('base', 0.1, 0.1), model('novision', 0.1, 0.1), model('vision', 0.1, 0.1, { modalities: ['text', 'image/png'] })];
  const out = selectWinner({ models, baseline: models[0], pct: 20, focus: 'ui', rows: tieRows });
  assert.equal(out.winner.id, 'vision');
});

test('excludes models that train on your data', () => {
  const models = [model('deepseek-v4.1-flash', 0.15, 0.6), model('contrib', 0.1, 0.2, { training: true })];
  const trainRows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| deepseek-v4.1-flash | 50 | 0 | 0 |
| contrib | 90 | 0 | 0 |`);
  const out = selectWinner({ models, baseline: models[0], pct: 200, focus: 'general', rows: trainRows });
  assert.equal(out.winner, undefined);
});

test('allows models whose training status is not published', () => {
  const models = [
    model('deepseek-v4.1-flash', 0.15, 0.6, { training: false, trainingKnown: true }),
    model('opencode-glm', 0.1, 0.2, { training: false, trainingKnown: false }),
  ];
  const rows2 = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| deepseek-v4.1-flash | 50 | 0 | 0 |
| opencode-glm | 90 | 0 | 0 |`);
  const out = selectWinner({ models, baseline: models[0], pct: 300, focus: 'general', rows: rows2 });
  assert.equal(out.winner.id, 'opencode-glm');
  assert.equal(out.winner.provider, 'opencode-go');
});

test('filters candidates to the selected provider and ignores cross-provider models', () => {
  const scopedRows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| base | 50 | 0 | 0 |
| same-provider | 70 | 0 | 0 |
| copilot-best | 95 | 0 | 0 |`);
  const models = [
    model('base', 0.1, 0.1),
    model('same-provider', 0.1, 0.1),
    model('copilot-best', 0.1, 0.1, {
      provider: 'github-copilot',
      configId: 'github-copilot/copilot-best',
      monthlyUsage: null,
    }),
  ];
  const out = selectWinner({
    models,
    baseline: models[0],
    pct: 20,
    focus: 'general',
    rows: scopedRows,
    provider: 'opencode-go',
  });
  assert.equal(out.winner.id, 'same-provider');

  const copilotBase = model('base', 0.1, 0.1, {
    provider: 'github-copilot',
    configId: 'github-copilot/base',
    monthlyUsage: null,
  });
  const copilotOut = selectWinner({
    models: [copilotBase, models[0], models[1], models[2]],
    baseline: copilotBase,
    pct: 20,
    focus: 'general',
    rows: scopedRows,
    provider: 'github-copilot',
  });
  assert.equal(copilotOut.winner.id, 'copilot-best');
});

test('rejects a provider that conflicts with the baseline model', () => {
  const models = [model('base', 0.1, 0.1), model('better', 0.1, 0.1)];
  const scopedRows = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| base | 50 | 0 | 0 |
| better | 90 | 0 | 0 |`);
  assert.throws(
    () => selectWinner({ models, baseline: models[0], pct: 20, focus: 'general', rows: scopedRows, provider: 'github-copilot' }),
    /provider/,
  );
});

test('effectiveRank applies focus weight and ui image bonus', () => {
  const row = { id: 'vision', rank: 50, focusWeights: { ui: 1 } };
  const vision = model('vision', 0.1, 0.1, { modalities: ['text', 'image/png'] });
  assert.equal(effectiveRank(row, vision, 'ui'), 52);
  assert.equal(effectiveRank(row, vision, 'general'), 50);
  assert.equal(effectiveRank(undefined, vision, 'ui'), -1);
});

test('fallback rungs include unpublished-training models and skip training models', () => {
  const models = [
    model('deepseek-v4.1-flash', 0.12, 0.48, { training: false, trainingKnown: true }),
    model('opencode-glm', 1.0, 2.0, { trainingKnown: false }),
    model('contrib', 1.0, 2.0, { training: true }),
  ];
  const rows2 = parseRankingTable(`| id | rank | ui | general |
| --- | --- | --- | --- |
| deepseek-v4.1-flash | 50 | 0 | 0 |
| opencode-glm | 90 | 0 | 0 |
| contrib | 90 | 0 | 0 |`);
  const out = selectWinner({ models, baseline: models[0], pct: 0, focus: 'general', rows: rows2 });
  assert.equal(out.winner, undefined);
  assert.deepEqual(
    out.rungs.map(r => r.model.id),
    ['opencode-glm'],
  );
});

test('carries updated when the table has an updated column and omits it otherwise', () => {
  const withUpdated = parseRankingTable(`| id | rank | ui | general | updated |
| --- | --- | --- | --- | --- |
| m | 50 | 0 | 0 | 2026-12-13 |`);
  assert.equal(withUpdated[0].updated, '2026-12-13');
  assert.deepEqual(withUpdated[0].focusWeights, { ui: 0, general: 0 });
  const withoutUpdated = parseRankingTable(`| id | rank | ui |
| --- | --- | --- |
| m | 50 | 0 |`);
  assert.equal('updated' in withoutUpdated[0], false);
});
