import { test } from 'node:test';
import assert from 'node:assert/strict';
import { slugify, presetName, buildPlan, planHash } from './plan.mjs';

const base = {
  fast: { model: 'opencode/hy4-flash-free', costRatio: 1, steps: 30 },
  medium: { model: 'opencode-go/deepseek-v4.1-flash', costRatio: 2, steps: 60, variant: 'high' },
  heavy: { model: 'opencode-go/glm-5.3', costRatio: 8, steps: 120 },
};

const M = (id, inUsd, outUsd, context = 128000, extra = {}) => ({
  provider: 'opencode-go',
  id,
  configId: `opencode-go/${id}`,
  inUsd,
  outUsd,
  blendUsd: Math.round((0.25 * inUsd + 0.75 * outUsd) * 1e6) / 1e6,
  context,
  tools: true,
  modalities: ['text'],
  ...extra,
});

const C = (id, inUsd, outUsd, extra = {}) => ({
  provider: 'github-copilot',
  id,
  configId: `github-copilot/${id}`,
  inUsd,
  outUsd,
  blendUsd: Math.round((0.25 * inUsd + 0.75 * outUsd) * 1e6) / 1e6,
  context: 128000,
  tools: true,
  modalities: ['text'],
  monthlyUsage: null,
  training: false,
  ...extra,
});

const copilotBase = {
  fast: { model: 'github-copilot/base', costRatio: 1, steps: 30 },
  medium: { model: 'github-copilot/base', costRatio: 2, steps: 60 },
  heavy: { model: 'github-copilot/base', costRatio: 2, steps: 120 },
};

test('slugify lowercases, drops non-ascii and collapses hyphens', () => {
  assert.equal(slugify('Best UI/UX — +30%'), 'best-ui-ux-30');
  assert.equal(slugify('a'.repeat(60)).length, 40);
});

test('presetName uses goal for zero and q<pct> otherwise, adding -2 on collision', () => {
  assert.equal(presetName({ focus: 'ui', pct: 0, existing: [] }), 'mix-ui-goal');
  assert.equal(presetName({ focus: 'ui', pct: 30, existing: [] }), 'mix-ui-q30');
  assert.equal(presetName({ focus: 'ui', pct: 30, existing: ['mix-ui-q30'] }), 'mix-ui-q30-2');
});

test('plan copies untouched tiers verbatim and only rewrites the target tier', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'ui worth +40%',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: '2026-12-13T10:00:00.000Z',
    catalogSha256: 'abc',
  });
  assert.equal(plan.preset, 'mix-ui-q40');
  assert.deepEqual(plan.tierConfig.candidates, []);
  assert.equal(plan.tierConfig.model, 'opencode-go/glm-5.3-flash');
  assert.equal(plan.tierConfig.variant, 'high');
  assert.equal(plan.presetBody.fast.model, 'opencode/hy4-flash-free');
  assert.equal(plan.presetBody.heavy.model, 'opencode-go/glm-5.3');
  assert.equal(plan.activate, '/preset mix-ui-q40');
  assert.equal(plan.reset, '/preset myopencode-mix');
});

test('plan blocks with rungs when the ceiling buys nothing', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3', 0.56, 1.76)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3', rank: 80, focusWeights: {} },
  ];
  const out = buildPlan({
    request: 'x',
    focus: 'general',
    pct: 30,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(out.blocked, 'no-upgrade-in-budget');
  assert.equal(out.rungs[0].model.id, 'glm-5.3');
});

test('costRatio is derived from the price ratio, not inherited', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'ui +40%',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(plan.tierConfig.costRatio, 2.1);
});

test('planHash is stable and 12 hex chars', () => {
  const p = { preset: 'mix-ui-q30', pct: 30 };
  assert.equal(planHash(p).length, 12);
  assert.equal(planHash(p), planHash({ pct: 30, preset: 'mix-ui-q30' }));
});

test('a cheaper winner keeps its tier band instead of dropping below the free tier', () => {
  const models = [M('deepseek-v4.1-flash', 0.15, 0.6), M('cheap', 0.05, 0.1)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'cheap', rank: 60, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'x',
    focus: 'general',
    pct: 50,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(plan.tierConfig.costRatio, 2);
});

test('plan carries the baseline costRatio so the gate can use it', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const p = buildPlan({
    request: 'x',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(p.baseline.costRatio, 2);
  assert.equal(typeof p.winner.blendUsd, 'number');
  assert.equal(typeof p.winner.deltaPct, 'number');
});

test('refuses to plan when the baseline is not in the ranking table', () => {
  const models = [M('unknown-model', 0.12, 0.48)];
  assert.throws(
    () =>
      buildPlan({
        request: 'x',
        focus: 'ui',
        pct: 10,
        tier: 'medium',
        activePreset: 'myopencode-mix',
        presets: { 'myopencode-mix': { ...base, medium: { model: 'opencode-go/unknown-model', costRatio: 2 } } },
        fallbackPresets: {},
        models,
        rows: [],
        catalogFetchedAt: 't',
        catalogSha256: 'abc',
      }),
    /ranked/,
  );
});

test('fallback target comes from the baseline preset, not a literal', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const p = buildPlan({
    request: 'x',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: { 'myopencode-mix': { opencode: ['custom-go'] } },
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.deepEqual(p.fallbackMapping.opencode, ['custom-go']);
});

test('plan carries the ranking pin and warns about unranked models', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const p = buildPlan({
    request: 'x',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
    rankingSource: '/tmp/ranking.json',
    rankingSha256: 'abc123',
    rankingFreshness: 'fresh',
    unranked: ['new-x'],
  });
  assert.deepEqual(p.unrankedModels, ['new-x']);
  assert.ok(p.warnings.some(w => w.includes('unranked') && w.includes('new-x')));
  assert.equal(p.rankingSource, '/tmp/ranking.json');
  assert.equal(p.rankingSha256, 'abc123');
  assert.equal(p.rankingFreshness, 'fresh');
});

test('opencode-go plans keep the Go monthly allowance and burn, and stay provider-scoped', () => {
  const models = [
    M('deepseek-v4.1-flash', 0.12, 0.48, 128000, { monthlyUsage: 10 }),
    M('glm-5.3-flash', 0.15, 0.5, 128000, { monthlyUsage: 10 }),
    C('copilot-super', 0.1, 0.1, { monthlyUsage: 99 }),
  ];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
    { id: 'copilot-super', rank: 95, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'ui +40%',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(plan.provider, 'opencode-go');
  assert.equal(plan.tierConfig.model, 'opencode-go/glm-5.3-flash');
  assert.equal(plan.quota.kind, 'go-monthly');
  assert.equal(plan.quota.allowance, 10);
  const expectedBurn = Math.round((plan.winner.blendUsd / 10) * 10000) / 100;
  assert.equal(plan.quota.burnPct, expectedBurn);
  assert.equal(plan.winner.burnPct, expectedBurn);
});

test('github-copilot plans use blend-proxy quota with null allowance and burn', () => {
  const models = [C('base', 2, 8), C('better', 3, 10, { monthlyUsage: 10 }), M('opencode-cheap', 0.01, 0.01, 128000, { monthlyUsage: 5 })];
  const rows = [
    { id: 'base', rank: 50, focusWeights: {} },
    { id: 'better', rank: 80, focusWeights: {} },
    { id: 'opencode-cheap', rank: 95, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'ui +50%',
    focus: 'ui',
    pct: 50,
    tier: 'medium',
    activePreset: 'mycopilot-ms-mid',
    presets: { 'mycopilot-ms-mid': copilotBase },
    fallbackPresets: {},
    models,
    rows,
    provider: 'github-copilot',
    catalogProvider: 'github-copilot',
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(plan.provider, 'github-copilot');
  assert.equal(plan.tierConfig.model, 'github-copilot/better');
  assert.deepEqual(plan.quota, { kind: 'none', allowance: null, burnPct: null });
  assert.equal(plan.winner.burnPct, null);
});

test('blocked github-copilot plans also carry the blend-proxy quota policy', () => {
  const models = [C('base', 2, 8), C('expensive', 20, 80)];
  const rows = [
    { id: 'base', rank: 50, focusWeights: {} },
    { id: 'expensive', rank: 80, focusWeights: {} },
  ];
  const plan = buildPlan({
    request: 'x',
    focus: 'general',
    pct: 10,
    tier: 'medium',
    activePreset: 'mycopilot-ms-mid',
    presets: { 'mycopilot-ms-mid': copilotBase },
    fallbackPresets: {},
    models,
    rows,
    catalogProvider: 'github-copilot',
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  });
  assert.equal(plan.blocked, 'no-upgrade-in-budget');
  assert.equal(plan.provider, 'github-copilot');
  assert.deepEqual(plan.quota, { kind: 'none', allowance: null, burnPct: null });
});

test('rejects a baseline provider that conflicts with the catalog or selected provider', () => {
  const models = [M('deepseek-v4.1-flash', 0.12, 0.48), M('glm-5.3-flash', 0.15, 0.5)];
  const rows = [
    { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
    { id: 'glm-5.3-flash', rank: 60, focusWeights: {} },
  ];
  const common = {
    request: 'x',
    focus: 'ui',
    pct: 40,
    tier: 'medium',
    activePreset: 'myopencode-mix',
    presets: { 'myopencode-mix': base },
    fallbackPresets: {},
    models,
    rows,
    catalogFetchedAt: 't',
    catalogSha256: 'abc',
  };
  assert.throws(() => buildPlan({ ...common, catalogProvider: 'github-copilot' }), /provider/);
  assert.throws(() => buildPlan({ ...common, provider: 'github-copilot' }), /provider/);
});

test('planHash changes with provider, quota and catalog pins', () => {
  const basePlan = {
    preset: 'mix-ui-q30',
    pct: 30,
    provider: 'opencode-go',
    quota: { kind: 'go-monthly', allowance: 10, burnPct: 4.2 },
    catalogSha256: 'a',
  };
  assert.notEqual(planHash(basePlan), planHash({ ...basePlan, provider: 'github-copilot' }));
  assert.notEqual(planHash(basePlan), planHash({ ...basePlan, quota: { kind: 'none', allowance: null, burnPct: null } }));
  assert.notEqual(planHash(basePlan), planHash({ ...basePlan, catalogSha256: 'b' }));
});
