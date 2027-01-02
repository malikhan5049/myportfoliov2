import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  FAMILY_MIN_CONTEXT,
  buildFamilyPlan,
  familyFallbackChain,
  familyPresetName,
  familyPresetNames,
  isEligibleFamilyModel,
} from './family.mjs';
import { planHash } from './plan.mjs';

const PROVIDER = 'github-copilot';
const FIXED_NOW = () => new Date('2026-12-16T00:00:00.000Z');

function model(id, overrides = {}) {
  return {
    provider: PROVIDER,
    id,
    configId: `${PROVIDER}/${id}`,
    name: id,
    context: 128000,
    inUsd: 1,
    outUsd: 1,
    blendUsd: 1,
    tools: true,
    reasoning: true,
    modalities: ['text'],
    outputModalities: ['text'],
    training: false,
    deprecated: false,
    releaseDate: '2026-01-01',
    ...overrides,
  };
}

function catalog(models) {
  return { fetchedAt: '2026-12-15T10:00:00.000Z', models };
}

function ranking(rows, overrides = {}) {
  return {
    rows: rows.map(row => ({ focusWeights: {}, ...row })),
    source: 'fixture-ranking.json',
    sha256: 'rank-sha',
    freshness: 'fresh',
    unranked: [],
    ...overrides,
  };
}

const SELECTION_MODELS = [
  model('economy', { blendUsd: 1, releaseDate: '2026-01-01' }),
  model('vision', { blendUsd: 1.8, modalities: ['text', 'image/png'], releaseDate: '2026-02-01' }),
  model('coder', { blendUsd: 1.8, releaseDate: '2026-03-01' }),
  model('backend-ace', { blendUsd: 3, releaseDate: '2026-03-15' }),
  model('frontier', { blendUsd: 8, releaseDate: '2026-04-01' }),
  model('too-expensive', { blendUsd: 40, releaseDate: '2026-05-01' }),
];

const SELECTION_RANKING = ranking([
  { id: 'economy', rank: 40 },
  { id: 'vision', rank: 62 },
  { id: 'coder', rank: 62 },
  { id: 'backend-ace', rank: 75, focusWeights: { backend: 5 } },
  { id: 'frontier', rank: 85 },
  { id: 'too-expensive', rank: 95 },
]);

function validInput(overrides = {}) {
  return {
    provider: PROVIDER,
    catalog: catalog(SELECTION_MODELS),
    ranking: SELECTION_RANKING,
    now: FIXED_NOW,
    ...overrides,
  };
}

test('family preset names are exactly fe/ms mid/top in fixed order', () => {
  assert.deepEqual(familyPresetNames('mycopilot'), ['mycopilot-fe-mid', 'mycopilot-fe-top', 'mycopilot-ms-mid', 'mycopilot-ms-top']);
  assert.equal(familyPresetName('custom', 'ms', 'top'), 'custom-ms-top');
  const plan = buildFamilyPlan(validInput({ prefix: 'custom' }));
  assert.equal(plan.kind, 'family');
  assert.equal(plan.provider, PROVIDER);
  assert.equal(plan.prefix, 'custom');
  assert.equal(plan.scope, 'repo');
  assert.equal(plan.rankingSource, 'fixture-ranking.json');
  assert.equal(plan.rankingSha256, 'rank-sha');
  assert.equal(plan.rankingFreshness, 'fresh');
  assert.equal(plan.catalogFetchedAt, '2026-12-15T10:00:00.000Z');
  assert.match(plan.catalogSha256, /^[0-9a-f]{64}$/);
  assert.equal(plan.catalogPath, null);
  assert.equal(plan.generatedAt, '2026-12-16T00:00:00.000Z');
  assert.deepEqual(plan.unrankedModels, []);
  assert.deepEqual(plan.warnings, []);
  assert.deepEqual(Object.keys(plan.presets), ['custom-fe-mid', 'custom-fe-top', 'custom-ms-mid', 'custom-ms-top']);
  for (const body of Object.values(plan.presets)) {
    for (const tier of Object.values(body)) {
      assert.deepEqual(Object.keys(tier).sort(), ['costRatio', 'description', 'model', 'steps']);
    }
  }
});

test('selection uses ui/image focus for fe and backend focus for ms', () => {
  const plan = buildFamilyPlan(validInput());
  const preset = name => plan.presets[name];
  assert.equal(preset('mycopilot-fe-mid').fast.model, 'github-copilot/economy');
  assert.equal(preset('mycopilot-fe-mid').medium.model, 'github-copilot/vision');
  assert.equal(preset('mycopilot-fe-mid').heavy.model, 'github-copilot/backend-ace');
  assert.equal(preset('mycopilot-fe-top').medium.model, 'github-copilot/vision');
  assert.equal(preset('mycopilot-fe-top').heavy.model, 'github-copilot/too-expensive');
  assert.equal(preset('mycopilot-ms-mid').fast.model, 'github-copilot/economy');
  assert.equal(preset('mycopilot-ms-mid').medium.model, 'github-copilot/coder');
  assert.equal(preset('mycopilot-ms-mid').heavy.model, 'github-copilot/backend-ace');
  assert.equal(preset('mycopilot-ms-top').medium.model, 'github-copilot/coder');
  assert.equal(preset('mycopilot-ms-top').heavy.model, 'github-copilot/too-expensive');
  // Tier shape is fixed for every band and family.
  for (const name of familyPresetNames()) {
    assert.equal(preset(name).fast.costRatio, 1);
    assert.equal(preset(name).fast.steps, 30);
    assert.equal(preset(name).medium.costRatio, 2);
    assert.equal(preset(name).medium.steps, 60);
    assert.equal(preset(name).heavy.costRatio, 2);
    assert.equal(preset(name).heavy.steps, 120);
  }
});

test('fast ties prefer stronger rank, then newer release date, then id', () => {
  const rankTie = buildFamilyPlan(
    validInput({
      catalog: catalog([
        model('old-strong', { blendUsd: 1, releaseDate: '2025-01-01' }),
        model('new-weak', { blendUsd: 1, releaseDate: '2026-06-01' }),
      ]),
      ranking: ranking([
        { id: 'old-strong', rank: 55 },
        { id: 'new-weak', rank: 50 },
      ]),
    }),
  );
  assert.equal(rankTie.presets['mycopilot-fe-mid'].fast.model, 'github-copilot/old-strong');

  const newerTie = buildFamilyPlan(
    validInput({
      catalog: catalog([
        model('aaa', { blendUsd: 1, releaseDate: '2025-01-01' }),
        model('ccc', { blendUsd: 1, releaseDate: '2026-05-01' }),
        model('bbb', { blendUsd: 1, releaseDate: '2026-05-01' }),
      ]),
      ranking: ranking([
        { id: 'aaa', rank: 50 },
        { id: 'ccc', rank: 50 },
        { id: 'bbb', rank: 50 },
      ]),
    }),
  );
  assert.equal(newerTie.presets['mycopilot-fe-mid'].fast.model, 'github-copilot/bbb');
  assert.equal(newerTie.presets['mycopilot-fe-mid'].medium.model, 'github-copilot/bbb');
});

test('mid heavy falls back to valuePick when no better candidate fits the 5x window', () => {
  const plan = buildFamilyPlan(
    validInput({
      catalog: catalog([
        model('economy', { blendUsd: 1, releaseDate: '2026-01-01' }),
        model('best2x', { blendUsd: 2, releaseDate: '2026-01-01' }),
        model('same-rank', { blendUsd: 3, releaseDate: '2026-01-01' }),
        model('expensive', { blendUsd: 10, releaseDate: '2026-01-01' }),
      ]),
      ranking: ranking([
        { id: 'economy', rank: 40 },
        { id: 'best2x', rank: 70 },
        { id: 'same-rank', rank: 70 },
        { id: 'expensive', rank: 90 },
      ]),
    }),
  );
  for (const family of ['fe', 'ms']) {
    const mid = plan.presets[`mycopilot-${family}-mid`];
    assert.equal(mid.fast.model, 'github-copilot/economy');
    assert.equal(mid.medium.model, 'github-copilot/best2x');
    assert.equal(mid.heavy.model, 'github-copilot/best2x');
    const top = plan.presets[`mycopilot-${family}-top`];
    assert.equal(top.medium.model, 'github-copilot/best2x');
    assert.equal(top.heavy.model, 'github-copilot/expensive');
  }
});

test('templates copy metadata only when present and never invent a variant', () => {
  const plan = buildFamilyPlan(
    validInput({
      mergedPresets: {
        'myopencode-fe-mid': {
          fast: {
            model: 'opencode/ignored',
            costRatio: 9,
            steps: 999,
            variant: 'high',
            readOnly: false,
            description: 'Free-first with deepseek-v4.1-flash and kimi-k3.2-flash',
            whenToUse: ['fe-fast'],
          },
          medium: { readOnly: true, description: 'step-5 routine work', whenToUse: ['fe-medium'], variant: 'medium' },
          heavy: { description: 'template fe heavy (deepseek-v4.1-flash)' },
        },
        'myopencode-ms-top': {
          heavy: { description: 'Free-first step-5 heavy', whenToUse: [] },
        },
      },
    }),
  );
  const presets = plan.presets;
  assert.deepEqual(presets['mycopilot-fe-mid'].fast, {
    model: 'github-copilot/economy',
    costRatio: 1,
    steps: 30,
    readOnly: false,
    description:
      'front-end mid fast tier for github-copilot (ui focus, rank 40/99): github-copilot/economy at $1.000/1M (read-only exploration; blended token-price proxy; no published quota).',
    whenToUse: ['fe-fast'],
  });
  assert.deepEqual(presets['mycopilot-fe-mid'].medium, {
    model: 'github-copilot/vision',
    costRatio: 2,
    steps: 60,
    readOnly: true,
    description:
      'front-end mid medium tier for github-copilot (ui focus, rank 62/99): github-copilot/vision at $1.800/1M (blended token-price proxy; no published quota).',
    whenToUse: ['fe-medium'],
  });
  assert.deepEqual(presets['mycopilot-fe-mid'].heavy, {
    model: 'github-copilot/backend-ace',
    costRatio: 2,
    steps: 120,
    description:
      'front-end mid high-reasoning tier for github-copilot (ui focus, rank 75/99): github-copilot/backend-ace at $3.000/1M (blended token-price proxy; no published quota).',
  });
  assert.deepEqual(presets['mycopilot-ms-mid'].fast, {
    model: 'github-copilot/economy',
    costRatio: 1,
    steps: 30,
    description:
      'microservice mid fast tier for github-copilot (backend focus, rank 40/99): github-copilot/economy at $1.000/1M (read-only exploration; blended token-price proxy; no published quota).',
  });
  assert.deepEqual(presets['mycopilot-ms-top'].heavy, {
    model: 'github-copilot/too-expensive',
    costRatio: 2,
    steps: 120,
    description:
      'microservice top high-reasoning tier for github-copilot (backend focus, rank 95/99): github-copilot/too-expensive at $40.000/1M (blended token-price proxy; no published quota).',
    whenToUse: [],
  });
  assert.equal(
    presets['mycopilot-fe-top'].heavy.description,
    'front-end top high-reasoning tier for github-copilot (ui focus, rank 95/99): github-copilot/too-expensive at $40.000/1M (blended token-price proxy; no published quota).',
  );
  for (const body of Object.values(presets)) {
    for (const tier of Object.values(body)) {
      assert.equal(Object.hasOwn(tier, 'variant'), false);
    }
  }

  // Descriptions describe the selected Copilot model, never the OpenCode
  // templates (which reference other models/prices) and never claim "free"
  // for a priced fast model.
  for (const body of Object.values(presets)) {
    for (const tier of Object.values(body)) {
      const description = tier.description.toLowerCase();
      assert.match(tier.description, new RegExp(`rank \\d+/99\\): ${tier.model.replace('/', '\\/')} at \\$`));
      for (const opencodeName of ['deepseek', 'kimi', 'step-5']) {
        assert.equal(description.includes(opencodeName), false, `${tier.model} description mentions ${opencodeName}`);
      }
      assert.equal(description.includes('free'), false, `${tier.model} description falsely claims free`);
    }
  }
  assert.equal(presets['mycopilot-fe-mid'].fast.description.includes('read-only exploration'), true);
});

test('only a zero blended price lets the fast description say free', () => {
  const plan = buildFamilyPlan(
    validInput({
      catalog: catalog([
        model('free-horse', { blendUsd: 0, releaseDate: '2026-01-01' }),
        model('priced', { blendUsd: 2, releaseDate: '2026-02-01' }),
      ]),
      ranking: ranking([
        { id: 'free-horse', rank: 45 },
        { id: 'priced', rank: 70 },
      ]),
    }),
  );
  const fast = plan.presets['mycopilot-fe-mid'].fast;
  assert.equal(fast.model, 'github-copilot/free-horse');
  assert.equal(
    fast.description,
    'front-end mid fast tier for github-copilot (ui focus, rank 45/99): github-copilot/free-horse at $0.000/1M (free; read-only exploration; blended token-price proxy; no published quota).',
  );
  assert.equal(plan.presets['mycopilot-ms-top'].heavy.description.includes('free'), false);
  assert.equal(
    plan.presets['mycopilot-ms-top'].heavy.description,
    'microservice top high-reasoning tier for github-copilot (backend focus, rank 70/99): github-copilot/priced at $2.000/1M (blended token-price proxy; no published quota).',
  );
});

test('fallback chains match the myopencode family, base and quota-fallback presets', () => {
  assert.deepEqual(familyFallbackChain('fe', 'mid'), ['myopencode-fe-mid', 'myopencode-fe-base', 'myopencode-quota-fallback']);
  const plan = buildFamilyPlan(validInput());
  const empty = [];
  assert.deepEqual(plan.fallbackPresets, {
    'mycopilot-fe-mid': {
      'github-copilot': ['myopencode-fe-mid', 'myopencode-fe-base', 'myopencode-quota-fallback'],
      opencode: empty,
      'opencode-go': empty,
    },
    'mycopilot-fe-top': {
      'github-copilot': ['myopencode-fe-top', 'myopencode-fe-base', 'myopencode-quota-fallback'],
      opencode: empty,
      'opencode-go': empty,
    },
    'mycopilot-ms-mid': {
      'github-copilot': ['myopencode-ms-mid', 'myopencode-ms-base', 'myopencode-quota-fallback'],
      opencode: empty,
      'opencode-go': empty,
    },
    'mycopilot-ms-top': {
      'github-copilot': ['myopencode-ms-top', 'myopencode-ms-base', 'myopencode-quota-fallback'],
      opencode: empty,
      'opencode-go': empty,
    },
  });
});

test('eligibility excludes ineligible models', () => {
  const baseModel = model('ok');
  const baseRow = { id: 'ok', rank: 50, focusWeights: {} };
  assert.equal(FAMILY_MIN_CONTEXT, 128000);
  assert.equal(isEligibleFamilyModel(baseModel, PROVIDER, baseRow), true);
  assert.equal(isEligibleFamilyModel(baseModel, PROVIDER, { ...baseRow, rank: 0 }), true);
  const excluded = [
    ['deprecated flag', model('m', { deprecated: true }), baseRow],
    ['deprecated status', model('m', { status: 'deprecated' }), baseRow],
    ['retired status', model('m', { status: 'retired' }), baseRow],
    ['unranked missing row', baseModel, undefined],
    ['non-finite rank', baseModel, { ...baseRow, rank: NaN }],
    ['negative rank', baseModel, { ...baseRow, rank: -1 }],
    ['no tools', model('m', { tools: false }), baseRow],
    ['missing tools', model('m', { tools: undefined }), baseRow],
    ['training', model('m', { training: true }), baseRow],
    ['small context', model('m', { context: 127999 }), baseRow],
    ['null blend', model('m', { blendUsd: null }), baseRow],
    ['undefined blend', model('m', { blendUsd: undefined }), baseRow],
    ['auto id', model('Auto'), baseRow],
    ['auto lowercase id', model('auto'), baseRow],
    ['wrong provider', model('m', { provider: 'opencode-go' }), baseRow],
    ['opencode console', model('m', { provider: 'opencode', inUsd: 0, outUsd: 0, blendUsd: 0 }), baseRow],
    ['null model', null, baseRow],
  ];
  for (const [label, candidate, row] of excluded) {
    assert.equal(isEligibleFamilyModel(candidate, PROVIDER, row), false, label);
  }
});

test('plan rejects invalid provider, prefix, scope, catalog, ranking pins and empty eligibility', () => {
  assert.throws(() => buildFamilyPlan(validInput({ provider: 'opencode-go' })), /blend-proxy provider/);
  assert.throws(() => buildFamilyPlan(validInput({ provider: 'opencode' })), /blend-proxy provider/);
  assert.throws(() => buildFamilyPlan(validInput({ provider: '' })), /requires a provider id/);
  assert.throws(() => buildFamilyPlan(validInput({ prefix: 'Bad_Prefix' })), /invalid preset prefix/);
  assert.throws(() => buildFamilyPlan(validInput({ prefix: '1bad' })), /invalid preset prefix/);
  assert.throws(() => buildFamilyPlan(validInput({ scope: 'workspace' })), /invalid scope/);
  assert.throws(() => buildFamilyPlan(validInput({ catalog: undefined })), /requires a provider catalog with models/);
  assert.throws(() => buildFamilyPlan(validInput({ catalog: catalog([]) })), /has no models/);
  assert.throws(() => buildFamilyPlan(validInput({ catalog: { models: SELECTION_MODELS } })), /requires catalog fetchedAt/);
  assert.throws(() => buildFamilyPlan(validInput({ ranking: undefined })), /requires ranking rows/);
  assert.throws(() => buildFamilyPlan(validInput({ ranking: ranking([], { sha256: '' }) })), /ranking sha256 pin/);
  assert.throws(() => buildFamilyPlan(validInput({ ranking: ranking([], { source: '' }) })), /ranking source pin/);
  assert.throws(() => buildFamilyPlan(validInput({ ranking: ranking([]) })), /ranking has no rows/);
  assert.throws(() => buildFamilyPlan(validInput({ mergedPresets: [] })), /mergedPresets must be an object map/);
  assert.throws(() => buildFamilyPlan(validInput({ now: 'not-a-date' })), /invalid family plan clock/);

  const allIneligible = buildFamilyPlan.bind(
    null,
    validInput({
      catalog: catalog([model('auto'), model('small', { context: 1000 }), model('no-tools', { tools: false }), model('unranked')]),
      ranking: ranking([
        { id: 'auto', rank: 50 },
        { id: 'small', rank: 50 },
        { id: 'no-tools', rank: 50 },
      ]),
    }),
  );
  assert.throws(allIneligible, /no eligible github-copilot models/);
});

test('plan carries unranked models and deduplicated warnings', () => {
  const plan = buildFamilyPlan(
    validInput({
      ranking: { ...SELECTION_RANKING, unranked: ['ghost'] },
      warnings: ['ranking note', 'ranking note'],
    }),
  );
  assert.deepEqual(plan.unrankedModels, ['ghost']);
  assert.deepEqual(plan.warnings, ['1 unranked model(s) excluded (rank -1): ghost', 'ranking note']);
});

test('planHash is deterministic and sensitive to scope, presets, fallback and pins', () => {
  const base = buildFamilyPlan(validInput());
  const hashOf = plan => planHash({ ...plan, request: undefined });
  const hash = hashOf(base);
  assert.equal(hash.length, 12);
  assert.equal(hashOf(buildFamilyPlan(validInput())), hash);
  const reordered = Object.fromEntries(Object.entries(base).reverse());
  assert.equal(hashOf(reordered), hash);

  assert.notEqual(hashOf(buildFamilyPlan(validInput({ scope: 'global' }))), hash);
  assert.notEqual(hashOf(buildFamilyPlan(validInput({ scope: 'both' }))), hash);
  assert.notEqual(hashOf(buildFamilyPlan(validInput({ prefix: 'other' }))), hash);
  assert.notEqual(
    hashOf(
      buildFamilyPlan(
        validInput({
          mergedPresets: { 'myopencode-fe-mid': { fast: { readOnly: true } } },
        }),
      ),
    ),
    hash,
  );
  assert.notEqual(
    hashOf({
      ...base,
      fallbackPresets: {
        ...base.fallbackPresets,
        'mycopilot-fe-mid': { 'github-copilot': ['other'] },
      },
    }),
    hash,
  );
  assert.notEqual(hashOf({ ...base, rankingSha256: 'other' }), hash);
  assert.notEqual(hashOf({ ...base, catalogSha256: '0'.repeat(64) }), hash);
  assert.notEqual(hashOf({ ...base, rankingSource: 'other.json' }), hash);
});
