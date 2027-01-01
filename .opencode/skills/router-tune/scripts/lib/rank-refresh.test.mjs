import { test } from 'node:test';
import assert from 'node:assert/strict';
import { buildCapabilityInputs, normaliseId, percentileMap, scoreSnapshot, validateSnapshot } from './rank-refresh.mjs';

const now = () => new Date('2026-12-15T10:00:00Z');
const makeModels = models => models;
const emptyLmarena = { status: 'error', fetchedAt: null, configs: {}, warnings: [] };
const emptyLivebench = { status: 'error', releaseDate: null, fetchedAt: null, items: [] };
const emptyBenchlm = { status: 'error', fetchedAt: null, items: [], attribution: 'Data from BenchLM.ai' };
const emptySwebench = { status: 'error', fetchedAt: null, items: [] };

function score(overrides = {}) {
  return scoreSnapshot({
    models: makeModels([{ id: 'gpt-a', name: 'GPT A' }]),
    lmarena: emptyLmarena,
    livebench: emptyLivebench,
    benchlm: emptyBenchlm,
    swebenchMultilingual: emptySwebench,
    overlay: null,
    bundledRows: [],
    now,
    ...overrides,
  });
}

const rowsById = snap => Object.fromEntries(snap.rows.map(row => [row.id, row]));

test('normaliseId strips provider, qualifiers and punctuation', () => {
  assert.equal(normaliseId('opencode-go/GLM-5.3 (Max)'), 'glm-5-3');
  assert.equal(normaliseId('anthropic/claude-sonnet-5-5'), 'claude-sonnet-5-5');
});

test('percentileMap normalises raw scores to 1..99 with tie-break by id', () => {
  const normalised = percentileMap(
    new Map([
      ['b', 10],
      ['a', 10],
      ['c', 5],
    ]),
  );
  assert.equal(normalised.get('a'), 99);
  assert.equal(normalised.get('b'), 66);
  assert.equal(normalised.get('c'), 33);
  assert.equal(percentileMap(new Map([['only', 0]])).get('only'), 99);
  assert.equal(percentileMap(new Map()).size, 0);
});

test('blends LMArena webdev, LiveBench composite and SWE-bench multilingual with 0..99 normalisation', () => {
  const models = makeModels([
    { id: 'alpha', name: 'Alpha' },
    { id: 'beta', name: 'Beta' },
    { id: 'gamma', name: 'Gamma' },
    { id: 'delta', name: 'Delta' },
  ]);
  const lmarena = {
    status: 'ok',
    fetchedAt: '2026-12-15T09:30:00.000Z',
    configs: {
      webdev: {
        status: 'ok',
        publishDate: '2026-11-21',
        items: [
          { modelName: 'alpha', rating: 1500 },
          { modelName: 'beta', rating: 1400 },
          { modelName: 'gamma', rating: 1300 },
          { modelName: 'delta', rating: 1200 },
        ],
      },
    },
  };
  const livebench = {
    status: 'ok',
    releaseDate: '2026-11-28',
    fetchedAt: '2026-12-15T09:31:00.000Z',
    items: [
      { slug: 'alpha', coding: 80, design: 100, longAgentic: 60, reasoning: 100, browser: 10, dataAnalysis: 20, research: 30 },
      { slug: 'beta', coding: 70, design: 50, longAgentic: 60, reasoning: 70 },
      { slug: 'gamma', coding: 60, design: 40, longAgentic: 80, reasoning: 60 },
      { slug: 'delta', coding: 50, design: 30, longAgentic: 20, reasoning: 40 },
    ],
  };
  const swebenchMultilingual = {
    status: 'ok',
    fetchedAt: '2026-12-15T09:33:00.000Z',
    items: [
      { slug: 'alpha', name: 'Alpha', score: 0.4 },
      { slug: 'beta', name: 'Beta', score: 0.9 },
      { slug: 'gamma', name: 'Gamma', score: 0.6 },
      { slug: 'delta', name: 'Delta', score: 0.2 },
    ],
  };
  const snap = score({
    models,
    lmarena,
    livebench,
    swebenchMultilingual,
  });
  assert.deepEqual(
    snap.rows.map(row => row.rank),
    [83, 82, 58, 25],
  );
  const byId = rowsById(snap);
  for (const id of ['alpha', 'beta', 'gamma', 'delta']) {
    assert.equal(byId[id].basis, 'blended');
    assert.deepEqual(byId[id].sources, ['lmarena', 'livebench', 'swebench-multilingual']);
    assert.equal(byId[id].updated, '2026-12-15');
  }
  assert.equal(byId.alpha.notes, 'blended: lmarena 99, livebench-benchlm 99, swebench-multilingual 50');
  assert.equal(byId.alpha.focusWeights.ui, 1);
  assert.equal(byId.alpha.focusWeights.general, 1);
  assert.equal(byId.alpha.focusWeights.backend, 0);
  assert.equal(byId.beta.focusWeights.backend, 1);
  assert.equal(byId.beta.focusWeights.ui, 0);
  assert.equal(byId.beta.focusWeights.general, 0);
  assert.equal(byId.gamma.focusWeights.backend, 0);
  assert.equal(byId.delta.focusWeights.backend, 0);
  assert.equal(snap.measured, true);
  assert.doesNotThrow(() => validateSnapshot(snap));
});

test('LiveBench composite prefers finite fields and falls back to BenchLM composite with variant selection', () => {
  const models = makeModels([
    { id: 'lb-full', name: 'LB Full' },
    { id: 'lb-partial', name: 'LB Partial' },
    { id: 'bench-only', name: 'Bench Only' },
    { id: 'bench-markdown', name: 'Bench Markdown' },
  ]);
  const livebench = {
    status: 'ok',
    releaseDate: '2026-11-28',
    fetchedAt: '2026-12-14T08:00:00.000Z',
    items: [
      { slug: 'lb-full-2026-12-01', coding: 80, design: 60, longAgentic: 70, reasoning: 90 },
      { slug: 'lb-full-v2', coding: 40, design: 20, longAgentic: 20, reasoning: 20 },
      { slug: 'lb-partial', coding: 40, reasoning: 60 },
    ],
  };
  const benchlm = {
    status: 'ok',
    fetchedAt: '2026-12-14T08:10:00.000Z',
    attribution: 'Data from BenchLM.ai',
    items: [
      { name: 'Bench Only', slug: 'bench-only', coding: 60, agentic: 70, reasoning: 80 },
      { name: 'Bench Only (Preview)', slug: 'bench-only-alt', coding: 30, agentic: 30, reasoning: 30 },
      { name: 'Bench Markdown', slug: 'bench-markdown', coding: 55 },
    ],
  };
  const snap = score({ models, livebench, benchlm });
  const byId = rowsById(snap);
  assert.deepEqual(
    snap.rows.map(row => row.id),
    ['lb-full', 'lb-partial', 'bench-only', 'bench-markdown'],
  );
  assert.deepEqual(
    snap.rows.map(row => row.rank),
    [99, 25, 74, 50],
  );
  assert.equal(byId['lb-full'].basis, 'livebench');
  assert.equal(byId['lb-partial'].basis, 'livebench');
  assert.equal(byId['bench-only'].basis, 'benchlm');
  assert.equal(byId['bench-markdown'].basis, 'benchlm');
  assert.deepEqual(byId['lb-full'].sources, ['livebench']);
  assert.deepEqual(byId['bench-only'].sources, ['benchlm']);
  assert.equal(byId['lb-full'].notes, 'livebench-benchlm 99');
  assert.equal(byId['lb-full'].focusWeights.general, 1);
  assert.equal(byId['bench-only'].focusWeights.general, 0);
  assert.equal(byId['lb-full'].focusWeights.ui, 0);
  assert.equal(snap.measured, true);
  assert.doesNotThrow(() => validateSnapshot(snap));
});

test('source matching handles normalized names, provider prefixes, parenthesised qualifiers and suffixes', () => {
  const models = makeModels([
    { id: 'glm-5-3', name: 'GLM 5.3' },
    { id: 'suffix-model', name: 'Suffix Model' },
    { id: 'named-model', name: 'Named Model' },
    { id: 'swe-named', name: 'Swe Named' },
  ]);
  const snap = score({
    models,
    lmarena: {
      status: 'ok',
      fetchedAt: '2026-12-15T09:30:00.000Z',
      configs: {
        webdev: {
          status: 'ok',
          publishDate: '2026-11-21',
          items: [{ modelName: 'opencode-go/GLM-5.3 (Max)', rating: 1400 }],
        },
      },
    },
    livebench: {
      status: 'ok',
      releaseDate: '2026-11-28',
      fetchedAt: '2026-12-14T08:00:00.000Z',
      items: [{ slug: 'suffix-model-20261201', coding: 70, design: 70, longAgentic: 70, reasoning: 70 }],
    },
    benchlm: {
      status: 'ok',
      fetchedAt: '2026-12-14T08:10:00.000Z',
      items: [{ name: 'Named Model', slug: 'different-slug', coding: 60, agentic: 60, reasoning: 60 }],
    },
    swebenchMultilingual: {
      status: 'ok',
      fetchedAt: '2026-12-14T08:20:00.000Z',
      items: [{ name: 'SWE Named', slug: 'other-swe', score: 0.6 }],
    },
  });
  const byId = rowsById(snap);
  assert.equal(byId['glm-5-3'].basis, 'lmarena-webdev');
  assert.equal(byId['glm-5-3'].rank, 99);
  assert.deepEqual(byId['glm-5-3'].sources, ['lmarena']);
  assert.equal(byId['glm-5-3'].focusWeights.ui, 1);
  assert.equal(byId['glm-5-3'].focusWeights.general, 1);
  assert.equal(byId['suffix-model'].basis, 'livebench');
  assert.deepEqual(byId['suffix-model'].sources, ['livebench']);
  assert.equal(byId['named-model'].basis, 'benchlm');
  assert.deepEqual(byId['named-model'].sources, ['benchlm']);
  assert.equal(byId['swe-named'].basis, 'swebench-multilingual');
  assert.deepEqual(byId['swe-named'].sources, ['swebench-multilingual']);
  assert.deepEqual(snap.unranked, []);
});

test('ambiguous source records are skipped with warnings naming all catalog ids', () => {
  const models = makeModels([
    { id: 'x1', name: 'X One' },
    { id: 'x2', name: 'X One' },
  ]);
  const snap = score({
    models,
    lmarena: {
      status: 'ok',
      configs: { webdev: { status: 'ok', items: [{ modelName: 'x-one', rating: 1200 }] } },
    },
    livebench: {
      status: 'ok',
      items: [{ slug: 'x-one', coding: 50, design: 50, longAgentic: 50, reasoning: 50 }],
    },
    benchlm: {
      status: 'ok',
      items: [{ name: 'X One', slug: 'x-one', coding: 50, agentic: 50, reasoning: 50 }],
    },
    swebenchMultilingual: {
      status: 'ok',
      items: [{ name: 'X One', slug: 'x-one', score: 0.5 }],
    },
  });
  assert.deepEqual(snap.rows, []);
  assert.deepEqual(snap.unranked, ['x1', 'x2']);
  for (const label of ['LMArena webdev', 'LiveBench', 'BenchLM', 'SWE-bench Multilingual']) {
    assert.ok(
      snap.warnings.some(
        warning => warning.startsWith(`${label} record`) && warning.includes('x-one') && warning.includes('x1') && warning.includes('x2'),
      ),
      `missing ambiguity warning for ${label}`,
    );
  }
  assert.ok(snap.warnings.some(warning => warning.includes('2 unranked model(s) excluded (rank -1): x1, x2')));
});

test('LMArena ranks tie by id and top quartile uses ceil(N * 0.25) cutoff', () => {
  const models = makeModels(['a', 'b', 'c', 'd', 'e'].map(id => ({ id, name: id.toUpperCase() })));
  const snap = score({
    models,
    lmarena: {
      status: 'ok',
      fetchedAt: '2026-12-15T09:30:00.000Z',
      configs: {
        webdev: {
          status: 'ok',
          publishDate: '2026-11-22',
          items: [
            { modelName: 'a', rating: 1500 },
            { modelName: 'b', rating: 1500 },
            { modelName: 'c', rating: 1400 },
            { modelName: 'd', rating: 1300 },
            { modelName: 'e', rating: 1200 },
          ],
        },
      },
    },
  });
  const byId = rowsById(snap);
  assert.deepEqual(
    snap.rows.map(row => row.rank),
    [99, 79, 59, 40, 20],
  );
  for (const id of ['a', 'b', 'c', 'd', 'e']) {
    assert.equal(byId[id].basis, 'lmarena-webdev');
    assert.deepEqual(byId[id].sources, ['lmarena']);
  }
  assert.equal(byId.a.focusWeights.ui, 1);
  assert.equal(byId.b.focusWeights.ui, 1);
  assert.equal(byId.c.focusWeights.ui, 0);
  assert.equal(byId.d.focusWeights.ui, 0);
  assert.equal(byId.e.focusWeights.ui, 0);
  assert.equal(byId.a.focusWeights.general, 1);
  assert.equal(byId.b.focusWeights.general, 1);
  assert.equal(byId.c.focusWeights.general, 0);
  assert.equal(byId.e.focusWeights.backend, 0);
});

test('overlay and bundled fallbacks rank, carry flags and leave unknown models unranked', () => {
  const models = makeModels([
    { id: 'o', name: 'O' },
    { id: 'b', name: 'B' },
    { id: 'u', name: 'U' },
  ]);
  const snap = score({
    models,
    overlay: [{ id: 'o', rank: 77, ui: 1, general: 0, backend: 0, notes: 'judged' }],
    bundledRows: [{ id: 'b', rank: 60, focusWeights: { ui: 0, general: 1, backend: 1 }, updated: '2026-12-13' }],
  });
  const byId = rowsById(snap);
  assert.deepEqual(
    snap.rows.map(row => row.id),
    ['o', 'b'],
  );
  assert.deepEqual(snap.unranked, ['u']);
  assert.equal(byId.o.rank, 77);
  assert.equal(byId.o.basis, 'agent-overlay');
  assert.deepEqual(byId.o.sources, ['agent-overlay']);
  assert.equal(byId.o.updated, '2026-12-15');
  assert.deepEqual(byId.o.focusWeights, { ui: 1, general: 0, backend: 0 });
  assert.ok(byId.o.notes.includes('judged'));
  assert.ok(byId.o.notes.includes('ui carried from agent-overlay'));

  assert.equal(byId.b.rank, 60);
  assert.equal(byId.b.basis, 'bundled');
  assert.deepEqual(byId.b.sources, ['bundled']);
  assert.equal(byId.b.updated, '2026-12-15');
  assert.deepEqual(byId.b.focusWeights, { ui: 0, general: 1, backend: 1 });
  assert.equal(
    byId.b.notes,
    'carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled',
  );
  assert.equal(snap.measured, false);
  assert.ok(snap.warnings.some(warning => warning.includes('1 unranked model(s) excluded (rank -1): u')));
  assert.equal(snap.sources.find(entry => entry.name === 'agent-overlay').status, 'ok');
  assert.equal(snap.sources.find(entry => entry.name === 'agent-overlay').items, 1);
  assert.equal(snap.sources.find(entry => entry.name === 'bundled').items, 1);
  assert.doesNotThrow(() => validateSnapshot(snap));
});

test('focus flag carry prefers overlay over bundled and defaults to zero', () => {
  const models = makeModels([
    { id: 'carry-overlay', name: 'Carry Overlay' },
    { id: 'carry-bundled', name: 'Carry Bundled' },
    { id: 'carry-none', name: 'Carry None' },
  ]);
  const snap = score({
    models,
    overlay: { rows: [{ id: 'carry-overlay', rank: 50, ui: 0, general: 1, backend: 1 }] },
    bundledRows: [
      { id: 'carry-overlay', rank: 20, focusWeights: { ui: 1, general: 0, backend: 0 } },
      { id: 'carry-bundled', rank: 40, focusWeights: { ui: 1, general: 0, backend: 1 } },
      { id: 'carry-none', rank: 5, focusWeights: {} },
    ],
  });
  const byId = rowsById(snap);
  assert.equal(byId['carry-overlay'].rank, 50);
  assert.equal(byId['carry-overlay'].basis, 'agent-overlay');
  assert.deepEqual(byId['carry-overlay'].focusWeights, { ui: 0, general: 1, backend: 1 });
  assert.deepEqual(byId['carry-overlay'].sources, ['agent-overlay']);
  assert.ok(byId['carry-overlay'].notes.includes('general carried from agent-overlay'));

  assert.equal(byId['carry-bundled'].rank, 40);
  assert.equal(byId['carry-bundled'].basis, 'bundled');
  assert.deepEqual(byId['carry-bundled'].focusWeights, { ui: 1, general: 0, backend: 1 });
  assert.deepEqual(byId['carry-bundled'].sources, ['bundled']);
  assert.ok(byId['carry-bundled'].notes.includes('ui carried from bundled'));

  assert.equal(byId['carry-none'].rank, 5);
  assert.equal(byId['carry-none'].basis, 'bundled');
  assert.deepEqual(byId['carry-none'].focusWeights, { ui: 0, general: 0, backend: 0 });
  assert.deepEqual(byId['carry-none'].sources, ['bundled']);
  assert.equal(byId['carry-none'].notes, 'carried from bundled table');
});

test('snapshot summary exposes sources, compact inputs and measured flag semantics', () => {
  const models = makeModels([{ id: 'm1', name: 'M1' }]);
  const lmarena = {
    status: 'ok',
    fetchedAt: '2026-12-15T09:30:00.000Z',
    configs: {
      webdev: {
        status: 'ok',
        publishDate: '2026-11-21',
        items: [
          {
            modelName: 'm1',
            organization: 'Org',
            rating: 1300,
            rank: 1,
            category: 'overall',
            publishDate: '2026-11-21',
          },
        ],
      },
    },
  };
  const livebench = {
    status: 'partial',
    releaseDate: '2026-11-28',
    fetchedAt: '2026-12-15T09:31:00.000Z',
    items: [
      {
        slug: 'm1',
        coding: 60,
        design: 50,
        longAgentic: 40,
        reasoning: 70,
        browser: 30,
        dataAnalysis: 20,
        research: 10,
      },
    ],
  };
  const benchlm = {
    status: 'ok',
    fetchedAt: '2026-12-15T09:32:00.000Z',
    warnings: ['benchlm note'],
    attribution: 'Data from BenchLM.ai',
    items: [
      {
        name: 'M1',
        slug: 'm1',
        coding: 55,
        agentic: 65,
        reasoning: 75,
        overall: 70,
        evidenceStatus: 'reported',
      },
    ],
  };
  const swebenchMultilingual = {
    status: 'ok',
    fetchedAt: '2026-12-15T09:33:00.000Z',
    items: [{ slug: 'm1', name: 'M1', score: 0.6 }],
  };
  const snap = score({ models, lmarena, livebench, benchlm, swebenchMultilingual });
  assert.deepEqual(snap.sources, [
    {
      name: 'lmarena',
      status: 'ok',
      configs: { webdev: { status: 'ok', publishDate: '2026-11-21' } },
      fetchedAt: '2026-12-15T09:30:00.000Z',
    },
    {
      name: 'livebench',
      status: 'partial',
      releaseDate: '2026-11-28',
      fetchedAt: '2026-12-15T09:31:00.000Z',
      items: 1,
    },
    {
      name: 'benchlm',
      status: 'ok',
      fetchedAt: '2026-12-15T09:32:00.000Z',
      items: 1,
      attribution: 'Data from BenchLM.ai',
      warnings: ['benchlm note'],
    },
    {
      name: 'swebench-multilingual',
      status: 'ok',
      fetchedAt: '2026-12-15T09:33:00.000Z',
      items: 1,
    },
    { name: 'agent-overlay', status: 'skipped', items: 0 },
    { name: 'bundled', status: 'ok', items: 0 },
  ]);
  assert.deepEqual(Object.keys(snap.inputs).sort(), ['benchlm', 'livebench', 'lmarena', 'swebenchMultilingual']);
  assert.equal(snap.inputs.lmarena.status, 'ok');
  assert.equal(snap.inputs.lmarena.configs.webdev.items.length, 1);
  assert.equal(snap.inputs.livebench.items.length, 1);
  assert.equal(snap.inputs.benchlm.attribution, 'Data from BenchLM.ai');
  assert.equal(snap.inputs.swebenchMultilingual.items.length, 1);
  assert.equal(snap.measured, true);
  assert.ok(snap.warnings.includes('benchlm note'));
  assert.equal(snap.rows[0].basis, 'blended');
  assert.equal(snap.rows[0].rank, 99);
  // Rank families are lmarena + livebench-benchlm (supplied by livebench) + swebench-multilingual;
  // the backend focus signal also consumed BenchLM coding, so benchlm is recorded as a source too.
  assert.deepEqual(snap.rows[0].sources, ['lmarena', 'livebench', 'swebench-multilingual', 'benchlm']);
  assert.equal(snap.rows[0].notes, 'blended: lmarena 99, livebench-benchlm 99, swebench-multilingual 99');
  assert.deepEqual(snap.rows[0].focusWeights, { ui: 1, general: 1, backend: 1 });

  const emptySnap = score({
    models,
    lmarena: { status: 'ok', fetchedAt: '2026-12-15T09:30:00.000Z', configs: { webdev: { status: 'ok', items: [] } } },
    livebench: { status: 'ok', releaseDate: '2026-11-28', fetchedAt: '2026-12-15T09:31:00.000Z', items: [] },
    benchlm: { status: 'ok', fetchedAt: '2026-12-15T09:32:00.000Z', items: [] },
    swebenchMultilingual: { status: 'ok', fetchedAt: '2026-12-15T09:33:00.000Z', items: [] },
  });
  assert.equal(emptySnap.measured, false);
  assert.deepEqual(emptySnap.unranked, ['m1']);
  assert.deepEqual(emptySnap.rows, []);

  const errorStatusSnap = score({
    models,
    livebench: {
      status: 'error',
      releaseDate: '2026-11-28',
      fetchedAt: '2026-12-15T09:31:00.000Z',
      items: [{ slug: 'm1', coding: 50, design: 50, longAgentic: 50, reasoning: 50 }],
    },
  });
  assert.equal(errorStatusSnap.measured, false);
  assert.deepEqual(errorStatusSnap.unranked, ['m1']);
  assert.deepEqual(errorStatusSnap.rows, []);
});

test('validateSnapshot still rejects non-finite ranks and invalid capability metrics', () => {
  assert.throws(
    () =>
      validateSnapshot({
        version: 1,
        rows: [{ id: 'x', rank: NaN, focusWeights: {} }],
        unranked: [],
        sources: [],
        fetchedAt: 't',
        measured: false,
        offline: false,
        inputs: {},
      }),
    /rank/,
  );
  const snap = score({
    models: makeModels([
      { id: 'm1', name: 'M1' },
      { id: 'unranked-one', name: 'Unranked One' },
    ]),
    lmarena: {
      status: 'ok',
      fetchedAt: '2026-12-15T09:30:00.000Z',
      configs: {
        webdev: {
          status: 'ok',
          publishDate: '2026-11-21',
          items: [{ modelName: 'm1', rating: 1300 }],
        },
      },
    },
  });
  assert.deepEqual(Object.keys(snap.capabilities).sort(), ['m1', 'unranked-one']);
  for (const entry of Object.values(snap.capabilities)) {
    assert.equal(typeof entry, 'object');
    assert.equal(typeof entry.scores, 'object');
  }
  assert.deepEqual(snap.unranked, ['unranked-one']);
  assert.doesNotThrow(() => validateSnapshot(snap));
  assert.throws(() => validateSnapshot({ ...snap, capabilities: { x: { scores: { general: { value: NaN } } } } }), /capability/i);
  assert.throws(() => validateSnapshot({ ...snap, capabilities: { x: { scores: { general: 0 } } } }), /capability/i);
});

test('buildCapabilityInputs exports selected source maps and dates for capabilities.mjs', () => {
  const models = [
    { id: 'm1', name: 'M1' },
    { id: 'm2', name: 'M2' },
  ];
  const lmarenaItem = { modelName: 'm1', rating: 1200 };
  const livebenchItem = { slug: 'm1', coding: 60 };
  const benchlmItem = { slug: 'm1', coding: 55 };
  const swebenchItem = { slug: 'm1', score: 0.5 };
  const inputs = buildCapabilityInputs({
    models,
    lmarenaWebdevById: new Map([['m1', lmarenaItem]]),
    livebenchById: new Map([['m1', livebenchItem]]),
    benchlmById: new Map([['m1', benchlmItem]]),
    swebenchById: new Map([['m1', swebenchItem]]),
    lmarena: {
      status: 'ok',
      fetchedAt: '2026-12-15T09:30:00.000Z',
      configs: { webdev: { status: 'ok', publishDate: '2026-11-21', items: [lmarenaItem] } },
    },
    livebench: { status: 'ok', releaseDate: '2026-11-28', fetchedAt: '2026-12-15T09:31:00.000Z', items: [livebenchItem] },
    benchlm: { status: 'ok', fetchedAt: '2026-12-15T09:32:00.000Z', items: [benchlmItem] },
    swebenchMultilingual: { status: 'ok', fetchedAt: '2026-12-15T09:33:00.000Z', items: [swebenchItem] },
  });
  assert.equal(inputs.models, models);
  assert.equal(inputs.lmarenaWebdevById.get('m1'), lmarenaItem);
  assert.equal(inputs.livebenchById.get('m1'), livebenchItem);
  assert.equal(inputs.benchlmById.get('m1'), benchlmItem);
  assert.equal(inputs.swebenchById.get('m1'), swebenchItem);
  assert.deepEqual(inputs.dates, {
    lmarenaWebdev: '2026-11-21',
    livebench: '2026-12-15',
    benchlm: '2026-12-15',
    swebenchMultilingual: '2026-12-15',
  });
});
