import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync, mkdtempSync, mkdirSync, writeFileSync, existsSync, unlinkSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { dispatch } from './profile.mjs';
import { saveRanking } from './lib/ranking-store.mjs';
import { normalizeItems, saveProviderCatalog } from './lib/catalog.mjs';
import { parseJsonc } from './lib/jsonc.mjs';

const payload = JSON.parse(readFileSync(new URL('../fixtures/catalog-sample.json', import.meta.url)));
const catalog = { models: normalizeItems('opencode-go', payload), fetchedAt: '2026-12-13T10:00:00.000Z', sha256: 'fixture' };
const rows = [
  { id: 'deepseek-v4.1-flash', rank: 50, focusWeights: {} },
  { id: 'glm-5.3', rank: 80, focusWeights: {} },
];
const presets = {
  'myopencode-mix': {
    fast: { model: 'opencode/hy4-flash-free', costRatio: 1, steps: 30 },
    medium: { model: 'opencode-go/deepseek-v4.1-flash', costRatio: 2, steps: 60 },
    heavy: { model: 'opencode-go/glm-5.3', costRatio: 8, steps: 120 },
  },
};
const fixtureDeps = {
  cwd: process.cwd(),
  dryRun: true,
  stateOverride: {},
  catalogOverride: catalog,
  rowsOverride: rows,
  presetsOverride: presets,
};

test('plan without a request exits 2 with usage', async () => {
  const out = await dispatch(['plan'], fixtureDeps);
  assert.equal(out.code, 2);
  assert.match(out.stderr, /usage/i);
});

test('plan --json emits a plan object with a hash', async () => {
  const out = await dispatch(['plan', 'ui worth it', '--tier', 'medium', '--pct', '300', '--json'], fixtureDeps);
  assert.equal(out.code, 0);
  const plan = JSON.parse(out.stdout);
  assert.equal(typeof plan.preset, 'string');
  assert.equal(plan.hash.length, 12);
});

test('plan reports rungs instead of a placebo when the budget buys nothing', async () => {
  const out = await dispatch(['plan', 'ui worth it', '--tier', 'medium', '--pct', '30', '--json'], fixtureDeps);
  assert.equal(out.code, 0);
  const plan = JSON.parse(out.stdout);
  assert.equal(plan.blocked, 'no-upgrade-in-budget');
  assert.equal(plan.rungs.length, 1);
});

test('apply without --from-plan refuses', async () => {
  const out = await dispatch(['apply'], fixtureDeps);
  assert.equal(out.code, 2);
  assert.match(out.stderr, /from-plan/i);
});

test('apply with a mismatched hash refuses', async () => {
  const out = await dispatch(['apply', '--from-plan', 'deadbeef1234'], fixtureDeps);
  assert.notEqual(out.code, 0);
  assert.match(out.stderr, /stale|mismatch|pending/i);
});

test('status reports the hazard for a foreign active preset', async () => {
  const out = await dispatch(['status', '--json'], {
    ...fixtureDeps,
    stateOverride: { activePreset: 'mix-elsewhere-q10' },
  });
  assert.match(out.stdout, /hazard/i);
});

test('unknown subcommand exits 2', async () => {
  const out = await dispatch(['frobnicate'], fixtureDeps);
  assert.equal(out.code, 2);
});

test('parses the percentage from the request when --pct is absent', async () => {
  const out = await dispatch(['plan', 'ui worth +30%', '--tier', 'medium', '--json'], fixtureDeps);
  assert.equal(out.code, 0);
  assert.equal(JSON.parse(out.stdout).pct, 30);
});

test("revert refuses while one of this repo's presets is active", async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-rev-'));
  mkdirSync(join(repo, '.opencode', 'router-profiles', 'baseline'), { recursive: true });
  writeFileSync(
    join(repo, '.opencode', 'opencode-model-router.overrides.jsonc'),
    '{\r\n  "presets": { "mix-x-q10": { "fast": { "model": "a" } } }\r\n}\r\n',
  );
  writeFileSync(join(repo, '.opencode', 'router-profiles', 'baseline', 'absent'), 'absent\n');
  const out = await dispatch(['revert'], { ...fixtureDeps, repoRoot: repo, stateOverride: { activePreset: 'mix-x-q10' } });
  assert.equal(out.code, 3);
  assert.match(out.stderr, /\/preset/);
});

test('revert removes the override file when none existed before', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-rev2-'));
  mkdirSync(join(repo, '.opencode', 'router-profiles', 'baseline'), { recursive: true });
  writeFileSync(join(repo, '.opencode', 'opencode-model-router.overrides.jsonc'), '{\r\n}\r\n');
  writeFileSync(join(repo, '.opencode', 'router-profiles', 'baseline', 'absent'), 'absent\n');
  const out = await dispatch(['revert'], { ...fixtureDeps, repoRoot: repo, stateOverride: {} });
  assert.equal(out.code, 0);
  assert.equal(existsSync(join(repo, '.opencode', 'opencode-model-router.overrides.jsonc')), false);
});

function refreshExecFile(ids = ['known', 'mystery']) {
  return (file, args, options, callback) => {
    callback(null, ids.map(id => `github-copilot/${id}`).join('\n'), '');
  };
}

function refreshFetch({
  known = ['known', 'mystery'],
  livebenchCsv = 'model,long_agentic,reasoning,coding,design\nknown,70,80,90,60\n',
  benchlmModels = [{ model: 'known', categoryScores: { coding: 85, agentic: 75, reasoning: 80 } }],
  benchlmMarkdown = '',
  swebenchHtml = '<table><tr><td><a href="/models/known">known</a></td><td><button>72.5</button></td></tr></table>',
  lmarenaRows = [
    {
      model_name: 'known',
      organization: 'acme',
      rating: 1500,
      rank: 1,
      category: 'overall',
      leaderboard_publish_date: '2026-11-22',
    },
  ],
  copilotCost = { input: 2, output: 8 },
} = {}) {
  return async url => {
    if (url === 'https://opencode.ai/inference/go/v1/models') {
      return {
        ok: true,
        json: async () => ({
          object: 'list',
          data: known.map(id => ({
            id,
            object: 'model',
            owned_by: 'opencode',
            name: id,
            type: 'chat',
            limit: { context: 128000, output: 16000 },
            capabilities: { tools: { supported: true } },
            modalities: { input: ['text'], output: ['text'] },
            release_date: '2026-12-01',
            cost: { text: { input: { price: 0.1 }, output: { price: 0.4 } } },
            go: { monthly_usage: { go: 10 }, training: false, zdr: true },
          })),
        }),
      };
    }
    if (url === 'https://opencode.ai/inference/v1/models') {
      return {
        ok: true,
        json: async () => ({
          object: 'list',
          data: known.map(id => ({
            id,
            object: 'model',
            owned_by: 'opencode',
            name: id,
            type: 'chat',
            limit: { context: 128000, output: 16000 },
            capabilities: { tools: { supported: true } },
            modalities: { input: ['text'], output: ['text'] },
            release_date: '2026-12-01',
            cost: { text: { input: { price: 0 }, output: { price: 0 } } },
          })),
        }),
      };
    }
    if (url === 'https://models.dev/api.json') {
      return {
        ok: true,
        json: async () => ({
          'github-copilot': {
            models: Object.fromEntries(
              known.map(id => [
                id,
                {
                  id,
                  name: id,
                  cost: copilotCost,
                  limit: { context: 128000, output: 16000 },
                  tool_call: true,
                  reasoning: true,
                  modalities: { input: ['text'], output: ['text'] },
                  release_date: '2026-12-01',
                },
              ]),
            ),
          },
        }),
      };
    }
    if (url === 'https://livebench.ai/') {
      return { ok: true, status: 200, text: async () => '<script src="/static/js/main.js"></script>' };
    }
    if (url.includes('livebench.ai/static/js/main')) {
      return { ok: true, status: 200, text: async () => 'const releaseDates = ["20261201"];' };
    }
    if (url.includes('livebench.ai/data/')) {
      return { ok: true, status: 200, text: async () => livebenchCsv };
    }
    if (url === 'https://benchlm.ai/api/data/leaderboard') {
      return { ok: true, status: 200, json: async () => ({ models: benchlmModels }) };
    }
    if (url === 'https://benchlm.ai/md/coding.md') {
      return { ok: true, status: 200, text: async () => benchlmMarkdown };
    }
    if (url === 'https://llm-stats.com/benchmarks/swe-bench-multilingual') {
      return { ok: true, status: 200, text: async () => swebenchHtml };
    }
    if (url.includes('datasets-server.huggingface.co')) {
      return {
        ok: true,
        json: async () => ({
          num_rows_total: lmarenaRows.length,
          rows: lmarenaRows.map(row => ({ row })),
        }),
      };
    }
    throw new Error(`unexpected fetch: ${url}`);
  };
}

function refreshDeps(repo, fetchImpl = refreshFetch(), execFileImpl = refreshExecFile()) {
  return {
    repoRoot: repo,
    fetchImpl,
    execFileImpl,
    env: { HF_TOKEN: 'hf-test' },
    now: () => new Date('2026-12-15T10:00:00Z'),
    pageDelayMs: 0,
    sleepImpl: async () => {},
  };
}

test('refresh fetches catalog and sources, writes a snapshot and reports unranked', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const out = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.measured, true);
  assert.ok(body.snapshotPath.endsWith('.json'));
  assert.deepEqual(body.unranked, ['mystery']);
  assert.equal(body.counts.total, 2);
  const snap = JSON.parse(readFileSync(body.snapshotPath, 'utf8'));
  assert.equal(snap.version, 2);
  assert.equal(snap.rows[0].rank, 99);
  assert.equal(snap.rows[0].basis, 'blended');
  assert.equal(snap.catalogPath, undefined);
  assert.equal(snap.catalogSha256, undefined);
  assert.equal(snap.capabilities.known.provider, undefined);
  assert.equal(snap.capabilities.known.facts, undefined);
  assert.deepEqual(
    body.catalogs.map(entry => entry.provider),
    ['opencode-go', 'opencode', 'github-copilot'],
  );
  for (const entry of body.catalogs) {
    assert.ok(entry.path.endsWith('.json'));
    assert.match(entry.sha256, /^[0-9a-f]{64}$/);
  }
  assert.match(body.catalogs[0].path, /catalog-opencode-go-\d{8}-\d{6}\.json$/);
  assert.equal(body.counts.blended, 1);
  assert.equal(body.counts.unranked, 1);
  const lmarenaSource = snap.sources.find(s => s.name === 'lmarena');
  assert.equal(lmarenaSource.configs.webdev.status, 'ok');
  assert.equal(lmarenaSource.configs.webdev.publishDate, '2026-11-22');
  const livebenchSource = snap.sources.find(s => s.name === 'livebench');
  assert.equal(livebenchSource.items, 1);
  assert.equal(livebenchSource.releaseDate, '20261201');
  assert.equal(livebenchSource.fetchedAt, '2026-12-15T10:00:00.000Z');
  const benchlmSource = snap.sources.find(s => s.name === 'benchlm');
  assert.equal(benchlmSource.items, 1);
  assert.equal(benchlmSource.attribution, 'Data from BenchLM.ai');
  assert.equal(benchlmSource.fetchedAt, '2026-12-15T10:00:00.000Z');
  const sweSource = snap.sources.find(s => s.name === 'swebench-multilingual');
  assert.equal(sweSource.items, 1);
  assert.equal(sweSource.fetchedAt, '2026-12-15T10:00:00.000Z');
});

test('refresh --offline makes no network call and preserves fetchedAt and offline flag', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-off-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const online = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(online.code, 0);
  const offlineOut = await dispatch(['refresh', '--offline', '--json'], {
    ...refreshDeps(repo, async () => {
      throw new Error('no network');
    }),
    now: () => new Date('2026-12-15T12:00:00Z'),
  });
  assert.equal(offlineOut.code, 0);
  const body = JSON.parse(offlineOut.stdout);
  assert.equal(body.offline, true);
  assert.equal(body.fetchedAt, '2026-12-15T10:00:00.000Z');
});

test('refresh --offline without cached catalog fails clearly', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-empty-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const out = await dispatch(['refresh', '--offline', '--json'], refreshDeps(repo));
  assert.equal(out.code, 3);
  assert.match(out.stderr, /no cached catalog/);
});

test('refresh skips network when the latest measured online snapshot is under 24h old', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-skip-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const first = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(first.code, 0);
  const firstBody = JSON.parse(first.stdout);
  const out = await dispatch(['refresh', '--json'], {
    ...refreshDeps(repo, async () => {
      throw new Error('network should not be called');
    }),
    now: () => new Date('2026-12-15T12:00:00Z'),
  });
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.skipped, true);
  assert.equal(body.fetchedAt, firstBody.fetchedAt);
  assert.equal(body.catalogPath, undefined);
  assert.equal(body.snapshotPath, firstBody.snapshotPath);
  assert.equal(body.rankingSha256, firstBody.rankingSha256);
});

test('refresh skip clamps slightly-future ageHours to zero in JSON and human output', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-skew-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  assert.equal((await dispatch(['refresh', '--json'], refreshDeps(repo))).code, 0);
  const skewed = {
    ...refreshDeps(repo, async () => {
      throw new Error('network should not be called');
    }),
    now: () => new Date('2026-12-15T09:30:00Z'),
  };
  const jsonOut = await dispatch(['refresh', '--json'], skewed);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const body = JSON.parse(jsonOut.stdout);
  assert.equal(body.skipped, true);
  assert.equal(body.ageHours, 0);
  assert.ok(body.ageHours >= 0);

  const humanOut = await dispatch(['refresh'], skewed);
  assert.equal(humanOut.code, 0, humanOut.stderr);
  assert.match(humanOut.stdout, /skip/i);
  assert.doesNotMatch(humanOut.stdout, /-\d+(\.\d+)?h old/);
  assert.match(humanOut.stdout, /0h old/);
});

test('refresh hits the network again once the snapshot is 25h old', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-stale-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const first = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(first.code, 0);
  const firstBody = JSON.parse(first.stdout);
  const deps = refreshDeps(repo);
  deps.now = () => new Date('2026-12-16T11:00:00Z');
  const out = await dispatch(['refresh', '--json'], deps);
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  assert.equal(body.fetchedAt, '2026-12-16T11:00:00.000Z');
  assert.notEqual(body.snapshotPath, firstBody.snapshotPath);
});

test('refresh --force fetches even when the cached snapshot is fresh', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-force-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  assert.equal((await dispatch(['refresh', '--json'], refreshDeps(repo))).code, 0);
  let calls = 0;
  const base = refreshFetch();
  const counting = async url => {
    calls += 1;
    return base(url);
  };
  const out = await dispatch(['refresh', '--force', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T11:00:00Z'),
  });
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  assert.ok(calls > 0);
  assert.equal(body.fetchedAt, '2026-12-15T11:00:00.000Z');
});

test('an offline snapshot does not satisfy the daily online skip', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-offline-skip-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  assert.equal((await dispatch(['refresh', '--json'], refreshDeps(repo))).code, 0);
  const offline = await dispatch(['refresh', '--offline', '--json'], refreshDeps(repo));
  assert.equal(offline.code, 0);
  assert.equal(JSON.parse(offline.stdout).offline, true);
  let calls = 0;
  const base = refreshFetch();
  const counting = async url => {
    calls += 1;
    return base(url);
  };
  const out = await dispatch(['refresh', '--json'], refreshDeps(repo, counting));
  assert.equal(out.code, 0);
  assert.ok(calls > 0);
  assert.notEqual(JSON.parse(out.stdout).skipped, true);
});

test('human refresh output explains the fresh skip and --force', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-human-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  assert.equal((await dispatch(['refresh', '--json'], refreshDeps(repo))).code, 0);
  const out = await dispatch(['refresh'], {
    ...refreshDeps(repo, async () => {
      throw new Error('network should not be called');
    }),
    now: () => new Date('2026-12-15T11:00:00Z'),
  });
  assert.equal(out.code, 0);
  assert.match(out.stdout, /skip/i);
  assert.match(out.stdout, /fresh/i);
  assert.match(out.stdout, /--force/);
});

test('refresh reports an invalid ranking overlay as a clean error', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-bad-overlay-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  mkdirSync(join(repo, '.opencode', 'router-profiles'), { recursive: true });
  writeFileSync(join(repo, '.opencode', 'router-profiles', 'ranking-overlay.json'), '{not json', 'utf8');
  const out = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(out.code, 3);
  assert.match(out.stderr, /invalid ranking overlay/);
});

const PLAN_MODELS = ['base-model', 'better-model', 'mystery'];

function planRefreshFetch() {
  return refreshFetch({
    known: PLAN_MODELS,
    livebenchCsv: 'model,long_agentic,reasoning,coding,design\nbase-model,40,45,50,45\nbetter-model,75,80,85,80\n',
    benchlmModels: [
      { model: 'base-model', categoryScores: { coding: 50, agentic: 45, reasoning: 45 } },
      { model: 'better-model', categoryScores: { coding: 80, agentic: 75, reasoning: 80 } },
    ],
    swebenchHtml:
      '<table><tr><td><a href="/models/base-model">base-model</a></td><td><button>55</button></td></tr><tr><td><a href="/models/better-model">better-model</a></td><td><button>80</button></td></tr></table>',
    lmarenaRows: [],
  });
}

function planRepoDeps(repo, fetchImpl = planRefreshFetch()) {
  return {
    repoRoot: repo,
    fetchImpl,
    execFileImpl: refreshExecFile(PLAN_MODELS),
    env: { HF_TOKEN: 'hf-test' },
    now: () => new Date('2026-12-15T10:00:00Z'),
    pageDelayMs: 0,
    sleepImpl: async () => {},
    stateOverride: {},
    presetsOverride: {
      'myopencode-mix': {
        fast: { model: 'opencode-go/base-model', costRatio: 1, steps: 30 },
        medium: { model: 'opencode-go/base-model', costRatio: 2, steps: 60 },
        heavy: { model: 'opencode-go/better-model', costRatio: 4, steps: 120 },
      },
    },
  };
}

test('plan refuses a missing or stale local ranking with a refresh instruction', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-plan-fresh-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = planRepoDeps(repo);
  const out = await dispatch(['plan', 'cheaper', '--json'], { ...deps, catalogOverride: catalog });
  assert.equal(out.code, 3);
  assert.match(out.stderr, /refresh/);
});

test('plan proceeds with unranked models, reports them, pins ranking sha, apply verifies it', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-plan-pin-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = planRepoDeps(repo);
  await dispatch(['refresh', '--json'], deps);
  const planOut = await dispatch(['plan', 'cheaper', '--json'], deps);
  assert.equal(planOut.code, 0);
  const plan = JSON.parse(planOut.stdout);
  assert.match(plan.rankingSha256, /^[0-9a-f]{12,64}$/);
  assert.ok(plan.warnings.some(w => w.includes('mystery')));
  const applyOut = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.equal(applyOut.code, 0);

  const plan2 = JSON.parse((await dispatch(['plan', 'cheaper', '--json'], deps)).stdout);
  writeFileSync(plan2.rankingSource, readFileSync(plan2.rankingSource, 'utf8') + '\n');
  const bad = await dispatch(['apply', '--from-plan', plan2.hash], deps);
  assert.equal(bad.code, 3);
  assert.match(bad.stderr, /ranking changed/);
});

test('plan human output lists unranked models once', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-plan-human-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = planRepoDeps(repo);
  await dispatch(['refresh', '--json'], deps);
  const out = await dispatch(['plan', 'cheaper'], deps);
  assert.equal(out.code, 0);
  assert.equal((out.stdout.match(/mystery/g) ?? []).length, 1);
});

test('plan after an online refresh reuses the cached catalog and a following refresh still skips with no network', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-plan-reuse-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const base = planRepoDeps(repo);
  const first = await dispatch(['refresh', '--json'], base);
  assert.equal(first.code, 0);
  let calls = 0;
  const forbidden = async url => {
    calls += 1;
    throw new Error(`network should not be called: ${url}`);
  };
  const later = () => new Date('2026-12-15T10:30:00Z');

  const planOut = await dispatch(['plan', 'cheaper', '--json'], { ...base, fetchImpl: forbidden, now: later });
  assert.equal(planOut.code, 0, planOut.stderr);
  assert.equal(calls, 0);

  const refreshOut = await dispatch(['refresh', '--json'], { ...base, fetchImpl: forbidden, now: later });
  assert.equal(refreshOut.code, 0, refreshOut.stderr);
  assert.equal(JSON.parse(refreshOut.stdout).skipped, true);
  assert.equal(calls, 0);
});

test('catalog reuses a fresh cached catalog and refetches once it is older than 24h', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-catalog-age-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  assert.equal((await dispatch(['refresh', '--json'], refreshDeps(repo))).code, 0);
  let calls = 0;
  const baseFetch = refreshFetch();
  const counting = async url => {
    calls += 1;
    return baseFetch(url);
  };

  const fresh = await dispatch(['catalog'], {
    repoRoot: repo,
    fetchImpl: counting,
    now: () => new Date('2026-12-15T11:00:00Z'),
  });
  assert.equal(fresh.code, 0);
  assert.equal(calls, 0);

  const stale = await dispatch(['catalog'], {
    repoRoot: repo,
    fetchImpl: counting,
    now: () => new Date('2026-12-16T10:01:00Z'),
  });
  assert.equal(stale.code, 0);
  assert.ok(calls > 0);
});

const overlayDir = repo => join(repo, '.opencode', 'router-profiles');
const overlayFileOf = repo => join(overlayDir(repo), 'ranking-overlay.json');
const fileSha256 = path => createHash('sha256').update(readFileSync(path, 'utf8')).digest('hex');

test('refresh skips when the ranking overlay is unchanged', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-overlay-same-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(
    overlayFile,
    JSON.stringify({ rows: [{ id: 'mystery', rank: 70, ui: 1, general: 0, backend: 1, notes: 'judged' }] }, null, 2),
  );

  const first = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const snapshot = JSON.parse(readFileSync(JSON.parse(first.stdout).snapshotPath, 'utf8'));
  assert.equal(snapshot.overlaySha256, fileSha256(overlayFile));

  const out = await dispatch(['refresh', '--json'], {
    ...refreshDeps(repo, async () => {
      throw new Error('network should not be called');
    }),
    now: () => new Date('2026-12-15T10:30:00Z'),
  });
  assert.equal(out.code, 0, out.stderr);
  assert.equal(JSON.parse(out.stdout).skipped, true);
});

test('overlay added after the snapshot does not invalidate the once-daily skip until forced', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-overlay-add-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const first = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const firstBody = JSON.parse(first.stdout);
  const firstSnap = JSON.parse(readFileSync(firstBody.snapshotPath, 'utf8'));
  assert.equal(firstSnap.overlaySha256, null);

  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(
    overlayFile,
    JSON.stringify({ rows: [{ id: 'mystery', rank: 70, ui: 1, general: 0, backend: 1, notes: 'judged' }] }, null, 2),
  );

  let calls = 0;
  const baseFetch = refreshFetch();
  const counting = async url => {
    calls += 1;
    return baseFetch(url);
  };
  const skipped = await dispatch(['refresh', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:30:00Z'),
  });
  assert.equal(skipped.code, 0, skipped.stderr);
  assert.equal(calls, 0);
  const skippedBody = JSON.parse(skipped.stdout);
  assert.equal(skippedBody.skipped, true);
  assert.equal(skippedBody.snapshotPath, firstBody.snapshotPath);
  assert.equal(skippedBody.rankingSha256, firstBody.rankingSha256);

  const out = await dispatch(['refresh', '--force', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:30:00Z'),
  });
  assert.equal(out.code, 0, out.stderr);
  assert.ok(calls > 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  const snapshot = JSON.parse(readFileSync(body.snapshotPath, 'utf8'));
  assert.equal(snapshot.overlaySha256, fileSha256(overlayFile));
  const mystery = snapshot.rows.find(row => row.id === 'mystery');
  assert.ok(mystery);
  assert.equal(mystery.basis, 'agent-overlay');
  assert.equal(mystery.rank, 70);
  assert.equal(snapshot.sources.find(s => s.name === 'agent-overlay').status, 'ok');
});

test('overlay changes and removal keep the once-daily skip until forced', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-overlay-change-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: 'mystery', rank: 70, ui: 1, general: 0, backend: 1 }] }, null, 2));
  const first = await dispatch(['refresh', '--json'], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const firstBody = JSON.parse(first.stdout);
  const firstSnap = JSON.parse(readFileSync(firstBody.snapshotPath, 'utf8'));

  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: 'mystery', rank: 66, ui: 1, general: 0, backend: 1 }] }, null, 2));
  const baseFetch = refreshFetch();
  let calls = 0;
  const counting = async url => {
    calls += 1;
    return baseFetch(url);
  };
  const skipped = await dispatch(['refresh', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:15:00Z'),
  });
  assert.equal(skipped.code, 0, skipped.stderr);
  assert.equal(calls, 0);
  const skippedBody = JSON.parse(skipped.stdout);
  assert.equal(skippedBody.skipped, true);
  assert.equal(skippedBody.rankingSha256, firstBody.rankingSha256);

  const changed = await dispatch(['refresh', '--force', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:15:00Z'),
  });
  assert.equal(changed.code, 0, changed.stderr);
  assert.ok(calls > 0);
  const changedBody = JSON.parse(changed.stdout);
  assert.notEqual(changedBody.skipped, true);
  const changedSnap = JSON.parse(readFileSync(changedBody.snapshotPath, 'utf8'));
  assert.notEqual(changedSnap.overlaySha256, firstSnap.overlaySha256);
  assert.equal(changedSnap.overlaySha256, fileSha256(overlayFile));
  assert.equal(changedSnap.rows.find(row => row.id === 'mystery').rank, 66);

  const callsBeforeRemoval = calls;
  unlinkSync(overlayFile);
  const skippedRemoval = await dispatch(['refresh', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:30:00Z'),
  });
  assert.equal(skippedRemoval.code, 0, skippedRemoval.stderr);
  assert.equal(calls, callsBeforeRemoval);
  assert.equal(JSON.parse(skippedRemoval.stdout).skipped, true);

  const removed = await dispatch(['refresh', '--force', '--json'], {
    ...refreshDeps(repo, counting),
    now: () => new Date('2026-12-15T10:30:00Z'),
  });
  assert.equal(removed.code, 0, removed.stderr);
  assert.ok(calls > callsBeforeRemoval);
  const removedBody = JSON.parse(removed.stdout);
  assert.notEqual(removedBody.skipped, true);
  const removedSnap = JSON.parse(readFileSync(removedBody.snapshotPath, 'utf8'));
  assert.equal(removedSnap.overlaySha256, null);
  assert.deepEqual(removedSnap.unranked, ['mystery']);
  assert.equal(removedSnap.sources.find(s => s.name === 'agent-overlay').status, 'skipped');
});

test('refresh with all measured sources failing marks the snapshot unmeasured and online plan refuses it', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-unmeasured-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const base = planRefreshFetch();
  const fetchImpl = async url => {
    if (
      url.includes('livebench.ai') ||
      url.includes('benchlm.ai') ||
      url.includes('llm-stats.com') ||
      url.includes('datasets-server.huggingface.co')
    ) {
      return { ok: false, status: 503 };
    }
    return base(url);
  };
  const deps = planRepoDeps(repo, fetchImpl);
  const out = await dispatch(['refresh', '--json'], deps);
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.measured, false);
  const snap = JSON.parse(readFileSync(body.snapshotPath, 'utf8'));
  assert.equal(snap.measured, false);
  assert.ok(snap.warnings.length > 0);
  const planOut = await dispatch(['plan', 'cheaper', '--json'], deps);
  assert.equal(planOut.code, 3);
  assert.match(planOut.stderr, /refresh/);
});

test('capabilities --json and --sort expose profiles for ranked and unranked models', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-capabilities-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = refreshDeps(repo);
  const refresh = await dispatch(['refresh', '--json'], deps);
  assert.equal(refresh.code, 0, refresh.stderr);
  const out = await dispatch(['capabilities', '--json', '--sort', 'frontend'], deps);
  assert.equal(out.code, 0, out.stderr);
  const body = JSON.parse(out.stdout);
  assert.ok(body.snapshotPath.endsWith('.json'));
  assert.equal(body.fetchedAt, '2026-12-15T10:00:00.000Z');
  assert.match(body.rankingSha256, /^[0-9a-f]{12,64}$/);
  assert.equal(body.provider, 'opencode-go');
  assert.match(body.catalogPath, /catalog-opencode-go-\d{8}-\d{6}\.json$/);
  assert.equal(body.catalogFetchedAt, '2026-12-15T10:00:00.000Z');
  assert.match(body.catalogSha256, /^[0-9a-f]{64}$/);
  assert.equal(body.capabilities.known.facts.context, 128000);
  assert.equal(body.capabilities.known.facts.price.blendUsd, 0.325);
  assert.equal(body.capabilities.known.scores.general.value, 75);
  assert.equal(body.capabilities.known.scores.general.scale, 'livebench-score');
  assert.equal(body.capabilities.known.scores.general.source, 'livebench');
  assert.equal(body.capabilities.known.scores.general.metric, 'composite');
  assert.equal(body.capabilities.known.scores.general.percentile, 100);
  assert.equal(body.capabilities.known.scores.reasoning.value, 80);
  assert.equal(body.capabilities.known.scores.reasoning.scale, 'livebench-score');
  assert.equal(body.capabilities.known.scores.reasoning.metric, 'reasoning');
  assert.equal(body.capabilities.known.scores.backend.value, 72.5);
  assert.equal(body.capabilities.known.scores.backend.scale, 'swebench-resolve');
  assert.equal(body.capabilities.known.scores.backend.source, 'swebench-multilingual');
  assert.equal(body.capabilities.known.scores.backend.metric, 'resolve');
  assert.equal(body.capabilities.known.scores.frontend.value, 1500);
  assert.equal(body.capabilities.known.scores.frontend.scale, 'lmarena-rating');
  assert.equal(body.capabilities.known.scores.frontend.source, 'lmarena');
  assert.equal(body.capabilities.known.scores.frontend.metric, 'webdev.overall');
  assert.equal(body.capabilities.known.scores.frontend.percentile, 100);
  assert.equal(body.capabilities.known.scores.agentic.value, 70);
  assert.equal(body.capabilities.known.scores.agentic.scale, 'livebench-score');
  assert.equal(body.capabilities.known.scores.agentic.metric, 'long_agentic');
  assert.equal(body.capabilities.known.scores.multimodal, null);
  assert.equal(body.capabilities.mystery.scores.general, null);
  assert.equal(body.capabilities.known.rank, 99);
  assert.equal(body.capabilities.mystery.rank, null);
  assert.deepEqual(Object.keys(body.capabilities), ['known', 'mystery']);

  const human = await dispatch(['capabilities', '--sort', 'frontend'], deps);
  assert.equal(human.code, 0, human.stderr);
  const lines = human.stdout.trim().split('\n');
  assert.match(lines[0], /rank\s+model id\s+capabilities\s+context\s+go limit$/);
  assert.doesNotMatch(lines[0], /blend/);
  const knownIndex = lines.findIndex(line => /\bknown\b/.test(line));
  const mysteryIndex = lines.findIndex(line => /\bmystery\b/.test(line));
  assert.ok(knownIndex > 1 && mysteryIndex > knownIndex);
  const cellsOf = line => line.trim().split(/\s{2,}/);
  assert.equal(cellsOf(lines[knownIndex])[2], 'FE, BE, Gen, Reasoning, Agentic');
  assert.equal(cellsOf(lines[mysteryIndex])[2], '-');

  const missing = await dispatch(['capabilities', '--json'], {
    repoRoot: mkdtempSync(join(tmpdir(), 'rt-capabilities-missing-')),
  });
  assert.equal(missing.code, 3);
  assert.match(missing.stderr, /refresh/);
  const badSort = await dispatch(['capabilities', '--sort', 'bogus'], deps);
  assert.equal(badSort.code, 2);
  assert.match(badSort.stderr, /sort/i);
});

test('capabilities sorts by percentile across scales and labels LB/BLM/SWE/LM values', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-capabilities-sort-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const fetchedAt = '2026-12-15T10:00:00.000Z';
  const metric = (value, scale, percentile, source, name) => ({
    value,
    scale,
    percentile,
    source,
    metric: name,
    date: '2026-12-01',
    confidence: 'measured',
  });
  const empty = { general: null, reasoning: null, backend: null, frontend: null, multimodal: null, agentic: null };
  const capability = (id, name, scores = {}) => ({
    id,
    name,
    scores: { ...empty, ...scores },
  });
  const capabilities = {
    'lb-top': capability('lb-top', 'LiveBench Top', {
      general: metric(75, 'livebench-score', 100, 'livebench', 'composite'),
    }),
    'blm-top': capability('blm-top', 'BenchLM Top', {
      general: metric(60, 'benchlm-score', 100, 'benchlm', 'composite'),
    }),
    'swe-top': capability('swe-top', 'SWE Top', {
      general: metric(72.5, 'swebench-resolve', 100, 'swebench-multilingual', 'resolve'),
    }),
    'blm-mid': capability('blm-mid', 'BenchLM Mid', {
      general: metric(40, 'benchlm-score', 50, 'benchlm', 'composite'),
    }),
    'lm-low': capability('lm-low', 'LM Low', {
      general: metric(1500, 'lmarena-rating', 50, 'lmarena', 'webdev.overall'),
    }),
    unmeasured: capability('unmeasured', 'Unmeasured'),
    'agent-small': capability('agent-small', 'Agent Small', {
      agentic: metric(0.33, 'livebench-score', 75, 'livebench', 'long_agentic'),
    }),
  };
  const model = (provider, id, name, context, blend) => ({
    provider,
    id,
    configId: `${provider}/${id}`,
    name,
    context,
    inUsd: provider === 'opencode' ? 0 : blend,
    outUsd: provider === 'opencode' ? 0 : blend,
    blendUsd: provider === 'opencode' ? 0 : blend,
    tools: true,
    reasoning: false,
    modalities: ['text'],
    outputModalities: ['text'],
  });
  const profilesDir = join(repo, '.opencode', 'router-profiles');
  const now = () => new Date(fetchedAt);
  saveProviderCatalog(
    profilesDir,
    'opencode-go',
    {
      fetchedAt,
      models: [
        model('opencode-go', 'lb-top', 'LiveBench Top', 100000, 1),
        model('opencode-go', 'blm-top', 'BenchLM Top', 200000, 0.5),
        model('opencode-go', 'swe-top', 'SWE Top', 110000, 0.9),
        model('opencode-go', 'blm-mid', 'BenchLM Mid', 80000, 0.8),
        model('opencode-go', 'agent-small', 'Agent Small', 64000, 0.3),
      ],
    },
    { now },
  );
  saveProviderCatalog(
    profilesDir,
    'opencode',
    {
      fetchedAt,
      models: [model('opencode', 'lm-low', 'LM Low', 50000, 0), model('opencode', 'unmeasured', 'Unmeasured', 32000, 0)],
    },
    { now },
  );
  saveRanking(
    profilesDir,
    {
      version: 2,
      fetchedAt,
      measured: true,
      offline: false,
      sources: [],
      inputs: {},
      rows: [],
      unranked: Object.keys(capabilities),
      capabilities,
    },
    { now },
  );
  const deps = { repoRoot: repo, now: () => new Date('2026-12-15T12:00:00Z') };

  const jsonOut = await dispatch(['capabilities', '--json'], deps);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const body = JSON.parse(jsonOut.stdout);
  assert.equal(body.provider, 'opencode-go');
  assert.deepEqual(Object.keys(body.capabilities), ['lb-top', 'blm-top', 'swe-top', 'blm-mid', 'agent-small']);
  assert.equal(body.capabilities['lm-low'], undefined);
  assert.equal(body.capabilities.unmeasured, undefined);
  assert.equal(body.capabilities['lb-top'].rank, null);
  assert.equal(body.capabilities['lb-top'].facts.context, 100000);
  assert.equal(body.capabilities['lb-top'].facts.price.blendUsd, 1);

  const opencodeOut = await dispatch(['capabilities', '--provider', 'opencode', '--json'], deps);
  assert.equal(opencodeOut.code, 0, opencodeOut.stderr);
  const opencodeBody = JSON.parse(opencodeOut.stdout);
  assert.equal(opencodeBody.provider, 'opencode');
  assert.match(opencodeBody.catalogPath, /catalog-opencode-\d{8}-\d{6}\.json$/);
  assert.deepEqual(Object.keys(opencodeBody.capabilities).sort(), ['lm-low', 'unmeasured']);

  const humanOut = await dispatch(['capabilities', '--sort', 'general'], deps);
  assert.equal(humanOut.code, 0, humanOut.stderr);
  const rows = humanOut.stdout.trim().split('\n').slice(2);
  const ids = ['lb-top', 'blm-top', 'swe-top', 'blm-mid', 'agent-small'];
  const rowIds = rows.map(line => ids.find(id => line.includes(id)));
  assert.deepEqual(rowIds, ['lb-top', 'blm-top', 'swe-top', 'blm-mid', 'agent-small']);
  assert.doesNotMatch(humanOut.stdout, /lm-low|unmeasured/);
  const lbTop = rows.find(line => line.includes('lb-top'));
  const blmTop = rows.find(line => line.includes('blm-top'));
  const sweTop = rows.find(line => line.includes('swe-top'));
  const cellsOf = line => line.trim().split(/\s{2,}/);
  assert.equal(cellsOf(lbTop)[2], 'Gen');
  assert.equal(cellsOf(blmTop)[2], 'Gen');
  assert.equal(cellsOf(sweTop)[2], 'Gen');
  assert.equal(cellsOf(rows.find(line => line.includes('agent-small')))[2], 'Agentic');

  const agenticOut = await dispatch(['capabilities', '--sort', 'agentic'], deps);
  assert.equal(agenticOut.code, 0, agenticOut.stderr);
  const agenticRows = agenticOut.stdout.trim().split('\n').slice(2);
  assert.match(agenticRows[0], /agent-small\b/);
  assert.equal(cellsOf(agenticRows[0])[2], 'Agentic');
});

test('capabilities prints the OpenCode Go plan limit column', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-capabilities-go-limit-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const fetchedAt = '2026-12-15T10:00:00.000Z';
  const empty = { general: null, reasoning: null, backend: null, frontend: null, multimodal: null, agentic: null };
  const capability = (id, name) => ({ id, name, scores: { ...empty } });
  const capabilities = {
    'kimi-k3': capability('kimi-k3', 'Kimi K3'),
    'deepseek-v4.1-flash': capability('deepseek-v4.1-flash', 'DeepSeek V4.1 Flash'),
    'beam-contributor': capability('beam-contributor', 'Beam Contributor'),
    'big-pickle': capability('big-pickle', 'Big Pickle'),
  };
  const model = (provider, id, name) => ({
    provider,
    id,
    configId: `${provider}/${id}`,
    name,
    context: 128000,
    inUsd: 0,
    outUsd: 0,
    blendUsd: 0,
    tools: true,
    reasoning: false,
    modalities: ['text'],
    outputModalities: ['text'],
  });
  const profilesDir = join(repo, '.opencode', 'router-profiles');
  const now = () => new Date(fetchedAt);
  saveProviderCatalog(
    profilesDir,
    'opencode-go',
    {
      fetchedAt,
      models: [
        model('opencode-go', 'kimi-k3', 'Kimi K3'),
        model('opencode-go', 'deepseek-v4.1-flash', 'DeepSeek V4.1 Flash'),
        model('opencode-go', 'beam-contributor', 'Beam Contributor'),
      ],
    },
    { now },
  );
  saveProviderCatalog(
    profilesDir,
    'opencode',
    {
      fetchedAt,
      models: [model('opencode', 'big-pickle', 'Big Pickle')],
    },
    { now },
  );
  saveRanking(
    profilesDir,
    {
      version: 2,
      fetchedAt,
      measured: true,
      offline: false,
      sources: [],
      inputs: {},
      rows: [],
      unranked: Object.keys(capabilities),
      capabilities,
    },
    { now },
  );
  const deps = { repoRoot: repo, now: () => new Date('2026-12-15T12:00:00Z') };

  const human = await dispatch(['capabilities'], deps);
  assert.equal(human.code, 0, human.stderr);
  const lines = human.stdout.trim().split('\n');
  assert.match(lines[0], /rank\s+model id\s+capabilities\s+context\s+go limit$/);
  assert.doesNotMatch(lines[0], /blend|copilot/);
  const cellsOf = id => {
    const line = lines.find(candidate => new RegExp(`(^|\\s)${id}(\\s|$)`).test(candidate));
    return line?.trim().split(/\s{2,}/);
  };
  assert.equal(cellsOf('kimi-k3').at(-1), '≈3,293/wk (98/5h) · $15/mo');
  assert.equal(cellsOf('deepseek-v4.1-flash').at(-1), '≈1,454,880/wk (43,300/5h) · $100/mo');
  assert.equal(cellsOf('beam-contributor').at(-1), '∞');
  assert.equal(cellsOf('big-pickle'), undefined);

  const openHuman = await dispatch(['capabilities', '--provider', 'opencode'], deps);
  assert.equal(openHuman.code, 0, openHuman.stderr);
  const openLines = openHuman.stdout.trim().split('\n');
  assert.match(openLines[0], /rank\s+model id\s+capabilities\s+context\s+cost$/);
  assert.doesNotMatch(openLines[0], /go limit|copilot/);
  const openLine = openLines.find(line => /\bbig-pickle\b/.test(line));
  assert.ok(openLine);
  assert.equal(
    openLine
      .trim()
      .split(/\s{2,}/)
      .at(-1),
    '$0.000/1M',
  );
});

test('refresh --provider github-copilot fetches only the Copilot catalog and probes local availability', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-refresh-copilot-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const urls = [];
  const baseFetch = refreshFetch();
  const fetchImpl = async (url, options) => {
    urls.push(String(url));
    return baseFetch(url, options);
  };
  let probeCalls = 0;
  const execFileImpl = (file, args, options, callback) => {
    probeCalls += 1;
    assert.equal(file, 'opencode');
    assert.deepEqual(args, ['models']);
    callback(null, 'github-copilot/known\ngithub-copilot/mystery\n', '');
  };
  const out = await dispatch(['refresh', '--provider', 'github-copilot', '--json'], {
    ...refreshDeps(repo),
    fetchImpl,
    execFileImpl,
  });
  assert.equal(out.code, 0, out.stderr);
  const body = JSON.parse(out.stdout);
  assert.deepEqual(
    body.catalogs.map(entry => entry.provider),
    ['github-copilot'],
  );
  assert.match(body.catalogs[0].path, /catalog-github-copilot-\d{8}-\d{6}\.json$/);
  assert.match(body.catalogs[0].sha256, /^[0-9a-f]{64}$/);
  assert.equal(
    urls.some(url => url === 'https://models.dev/api.json'),
    true,
  );
  assert.equal(
    urls.some(url => url.includes('opencode.ai/inference')),
    false,
  );
  assert.equal(probeCalls, 1);
  assert.equal(body.counts.total, 2);
  const snap = JSON.parse(readFileSync(body.snapshotPath, 'utf8'));
  assert.equal(snap.version, 2);
  assert.equal(snap.catalogPath, undefined);
  assert.equal(snap.rows.find(row => row.id === 'known').rank, 99);
  assert.deepEqual(snap.unranked, ['mystery']);
});

test('capabilities --provider github-copilot lists Copilot prices and no Go limit column', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-capabilities-copilot-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = refreshDeps(repo);
  const refresh = await dispatch(['refresh', '--json'], deps);
  assert.equal(refresh.code, 0, refresh.stderr);

  const jsonOut = await dispatch(['capabilities', '--provider', 'github-copilot', '--json'], deps);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const body = JSON.parse(jsonOut.stdout);
  assert.equal(body.provider, 'github-copilot');
  assert.match(body.catalogPath, /catalog-github-copilot-\d{8}-\d{6}\.json$/);
  assert.match(body.catalogSha256, /^[0-9a-f]{64}$/);
  assert.deepEqual(Object.keys(body.capabilities), ['known', 'mystery']);
  assert.equal(body.capabilities.known.facts.context, 128000);
  assert.equal(body.capabilities.known.facts.price.blendUsd, 6.5);
  assert.equal(body.capabilities.known.rank, 99);
  assert.equal(body.capabilities.mystery.rank, null);

  const human = await dispatch(['capabilities', '--provider', 'github-copilot'], deps);
  assert.equal(human.code, 0, human.stderr);
  const lines = human.stdout.trim().split('\n');
  assert.match(lines[0], /rank\s+model id\s+capabilities\s+context\s+copilot cost$/);
  assert.doesNotMatch(lines[0], /go limit|blend/);
  const cellsOf = id => {
    const line = lines.find(candidate => new RegExp(`(^|\\s)${id}(\\s|$)`).test(candidate));
    return line?.trim().split(/\s{2,}/);
  };
  assert.equal(cellsOf('known')[2], 'FE, BE, Gen, Reasoning, Agentic');
  assert.equal(cellsOf('known')[3], '128000');
  assert.equal(cellsOf('known').at(-1), '$6.500/1M');
  assert.equal(cellsOf('mystery')[2], '-');
  assert.equal(cellsOf('mystery').at(-1), '$6.500/1M');
});

test('apply rejects a moved or changed provider catalog pin and a moved ranking', async () => {
  const repo = mkdtempSync(join(tmpdir(), 'rt-plan-catalog-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const deps = planRepoDeps(repo);
  assert.equal((await dispatch(['refresh', '--json'], deps)).code, 0);

  const planOut = await dispatch(['plan', 'cheaper', '--json'], deps);
  assert.equal(planOut.code, 0, planOut.stderr);
  const plan = JSON.parse(planOut.stdout);
  assert.equal(plan.catalogProvider, 'opencode-go');
  assert.match(plan.catalogPath, /catalog-opencode-go-\d{8}-\d{6}\.json$/);
  assert.match(plan.catalogSha256, /^[0-9a-f]{64}$/);

  const profilesDir = join(repo, '.opencode', 'router-profiles');
  const original = JSON.parse(readFileSync(plan.catalogPath, 'utf8'));
  const newerPath = saveProviderCatalog(
    profilesDir,
    'opencode-go',
    {
      fetchedAt: '2026-12-15T11:00:00.000Z',
      models: original.models,
    },
    { now: () => new Date('2026-12-15T11:00:00Z') },
  );
  assert.notEqual(newerPath, plan.catalogPath);

  const moved = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.equal(moved.code, 3);
  assert.match(moved.stderr, /provider catalog moved|moved or replaced/);
  unlinkSync(newerPath);

  const replanOut = await dispatch(['plan', 'cheaper', '--json'], deps);
  assert.equal(replanOut.code, 0, replanOut.stderr);
  const replan = JSON.parse(replanOut.stdout);
  const originalRaw = readFileSync(replan.catalogPath, 'utf8');
  const tampered = JSON.parse(originalRaw);
  tampered.models[0].blendUsd = 99;
  writeFileSync(replan.catalogPath, JSON.stringify(tampered, null, 2), 'utf8');

  const changed = await dispatch(['apply', '--from-plan', replan.hash], deps);
  assert.equal(changed.code, 3);
  assert.match(changed.stderr, /provider catalog changed/);
  writeFileSync(replan.catalogPath, originalRaw, 'utf8');

  const rankingPlanOut = await dispatch(['plan', 'cheaper', '--json'], deps);
  assert.equal(rankingPlanOut.code, 0, rankingPlanOut.stderr);
  const rankingPlan = JSON.parse(rankingPlanOut.stdout);
  const rankingSnapshot = JSON.parse(readFileSync(rankingPlan.rankingSource, 'utf8'));
  const movedRanking = saveRanking(profilesDir, rankingSnapshot, { now: () => new Date('2026-12-15T11:00:00Z') });
  assert.notEqual(movedRanking.path, rankingPlan.rankingSource);
  const movedRankingApply = await dispatch(['apply', '--from-plan', rankingPlan.hash], deps);
  assert.equal(movedRankingApply.code, 3);
  assert.match(movedRankingApply.stderr, /ranking moved|moved or replaced/);
});

const FAMILY_FETCHED_AT = '2026-12-15T10:00:00.000Z';
const FAMILY_NOW = () => new Date('2026-12-15T11:00:00.000Z');

function familyModel(id, { blendUsd = 1, releaseDate = '2026-01-01', modalities = ['text'] } = {}) {
  return {
    provider: 'github-copilot',
    id,
    configId: `github-copilot/${id}`,
    name: id,
    context: 128000,
    inUsd: blendUsd,
    outUsd: blendUsd,
    blendUsd,
    tools: true,
    reasoning: true,
    modalities,
    outputModalities: ['text'],
    training: false,
    trainingKnown: false,
    deprecated: false,
    releaseDate,
  };
}

function familyRepo() {
  const repo = mkdtempSync(join(tmpdir(), 'rt-family-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const profilesDir = join(repo, '.opencode', 'router-profiles');
  const saveNow = () => new Date(FAMILY_FETCHED_AT);
  saveProviderCatalog(
    profilesDir,
    'github-copilot',
    {
      fetchedAt: FAMILY_FETCHED_AT,
      models: [
        familyModel('econ', { blendUsd: 1 }),
        familyModel('vision', { blendUsd: 1.5, releaseDate: '2026-02-01', modalities: ['text', 'image/png'] }),
        familyModel('strong', { blendUsd: 4, releaseDate: '2026-03-01' }),
      ],
    },
    { now: saveNow },
  );
  saveRanking(
    profilesDir,
    {
      version: 2,
      fetchedAt: FAMILY_FETCHED_AT,
      measured: true,
      offline: false,
      sources: [],
      inputs: {},
      rows: [
        { id: 'econ', rank: 40, focusWeights: {} },
        { id: 'vision', rank: 60, focusWeights: { ui: 2 } },
        { id: 'strong', rank: 80, focusWeights: { backend: 3 } },
      ],
      unranked: [],
    },
    { now: saveNow },
  );
  return repo;
}

const familySmokeDeps = repo => ({ repoRoot: repo, now: FAMILY_NOW, presetsOverride: {} });

test('family --json emits four presets, a hash and a matching pending plan', async () => {
  const repo = familyRepo();
  const deps = familySmokeDeps(repo);
  const out = await dispatch(['family', '--provider', 'github-copilot', '--prefix', 'mycopilot', '--scope', 'repo', '--json'], deps);
  assert.equal(out.code, 0, out.stderr);
  const plan = JSON.parse(out.stdout);
  assert.equal(plan.kind, 'family');
  assert.equal(plan.provider, 'github-copilot');
  assert.deepEqual(Object.keys(plan.presets), ['mycopilot-fe-mid', 'mycopilot-fe-top', 'mycopilot-ms-mid', 'mycopilot-ms-top']);
  assert.equal(plan.presets['mycopilot-fe-mid'].fast.model, 'github-copilot/econ');
  assert.equal(plan.presets['mycopilot-fe-mid'].medium.model, 'github-copilot/vision');
  assert.equal(plan.presets['mycopilot-fe-mid'].heavy.model, 'github-copilot/strong');
  assert.equal(plan.presets['mycopilot-fe-top'].heavy.model, 'github-copilot/strong');
  assert.equal(plan.presets['mycopilot-ms-mid'].heavy.model, 'github-copilot/strong');
  assert.match(plan.hash, /^[0-9a-f]{12}$/);
  assert.equal(plan.rankingFreshness, 'fresh');
  const pending = JSON.parse(readFileSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json'), 'utf8'));
  assert.deepEqual(pending, plan);
});

test('family human output has the hash and preset name; invalid scope or provider exits 2', async () => {
  const repo = familyRepo();
  const deps = familySmokeDeps(repo);
  const jsonOut = await dispatch(['family', '--provider', 'github-copilot', '--prefix', 'mycopilot', '--scope', 'repo', '--json'], deps);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const plan = JSON.parse(jsonOut.stdout);

  const human = await dispatch(['family', '--provider', 'github-copilot', '--prefix', 'mycopilot', '--scope', 'repo'], deps);
  assert.equal(human.code, 0, human.stderr);
  assert.match(human.stdout, new RegExp(`hash: ${plan.hash}`));
  assert.match(human.stdout, /mycopilot-fe-mid/);
  assert.match(human.stdout, /fallback \(github-copilot\): myopencode-fe-mid -> myopencode-fe-base -> myopencode-quota-fallback/);

  const badScope = await dispatch(['family', '--scope', 'workspace', '--json'], deps);
  assert.equal(badScope.code, 2);
  assert.match(badScope.stderr, /unknown scope/);
  const badProvider = await dispatch(['family', '--provider', 'nope', '--json'], deps);
  assert.equal(badProvider.code, 2);
  assert.match(badProvider.stderr, /unknown provider/);
  const badPrefix = await dispatch(['family', '--prefix', 'Bad_Prefix', '--json'], deps);
  assert.equal(badPrefix.code, 2);
  assert.match(badPrefix.stderr, /invalid prefix/);
});

const FAMILY_PRESET_NAMES = ['mycopilot-fe-mid', 'mycopilot-fe-top', 'mycopilot-ms-mid', 'mycopilot-ms-top'];
const HAND_WRITTEN_PRESETS = {
  'myopencode-fe-mid': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-fe-base': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-fe-top': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-ms-mid': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-ms-base': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-ms-top': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
  'myopencode-quota-fallback': { fast: { model: 'github-copilot/econ', costRatio: 1, steps: 30 } },
};

function familyHome() {
  return mkdtempSync(join(tmpdir(), 'rt-family-home-'));
}

function writeGlobalOverride(home, extraPresets = {}) {
  const dir = join(home, '.config', 'opencode');
  mkdirSync(dir, { recursive: true });
  const file = join(dir, 'opencode-model-router.overrides.jsonc');
  const presets = { ...HAND_WRITTEN_PRESETS, ...extraPresets };
  const body = Object.entries(presets)
    .map(([name, value]) => `    ${JSON.stringify(name)}: ${JSON.stringify(value)}`)
    .join(',\n');
  const text = `// hand-written global overrides\n{\n  "handWritten": true,\n  "presets": {\n${body}\n  }\n}\n`;
  writeFileSync(file, text, 'utf8');
  return { file, text };
}

function expectedChain(family, band) {
  return [`myopencode-${family}-${band}`, `myopencode-${family}-base`, 'myopencode-quota-fallback'];
}

async function familyPlanFor(repo, home, scope) {
  const deps = { repoRoot: repo, homeDir: home, now: FAMILY_NOW };
  const out = await dispatch(['family', '--provider', 'github-copilot', '--prefix', 'mycopilot', '--scope', scope, '--json'], deps);
  assert.equal(out.code, 0, out.stderr);
  return { deps, plan: JSON.parse(out.stdout) };
}

function assertFamilyWritten(file, expectedNames = FAMILY_PRESET_NAMES) {
  const raw = readFileSync(file, 'utf8');
  const doc = parseJsonc(raw);
  for (const name of expectedNames) {
    assert.ok(doc.presets?.[name], `missing preset ${name}`);
    const [, family, band] = name.split('-');
    assert.deepEqual(doc.fallback?.presets?.[name]?.['github-copilot'], expectedChain(family, band));
  }
  const markers = (raw.match(/router-tune:presets \(managed\)/g) ?? []).length;
  assert.equal(markers, 1);
}

test('apply family plan with scope both writes repo and global overrides and preserves hand-written global bytes', async () => {
  const repo = familyRepo();
  const home = familyHome();
  const globalFile = writeGlobalOverride(home);
  const { deps, plan } = await familyPlanFor(repo, home, 'both');
  assert.equal(plan.scope, 'both');

  const out = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.equal(out.code, 0, out.stderr);

  const repoFile = join(repo, '.opencode', 'opencode-model-router.overrides.jsonc');
  assertFamilyWritten(repoFile);
  assertFamilyWritten(globalFile.file);
  assert.ok(out.stdout.includes(repoFile));
  assert.ok(out.stdout.includes(globalFile.file));

  const globalRaw = readFileSync(globalFile.file, 'utf8');
  assert.ok(globalRaw.includes('// hand-written global overrides'));
  assert.ok(globalRaw.includes('"handWritten": true'));
  const globalDoc = parseJsonc(globalRaw);
  assert.equal(globalDoc.handWritten, true);
  assert.deepEqual(globalDoc.presets['myopencode-fe-mid'], HAND_WRITTEN_PRESETS['myopencode-fe-mid']);
  assert.equal(existsSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json')), false);
});

test('apply family plan with scope global writes only the global override file', async () => {
  const repo = familyRepo();
  const home = familyHome();
  const globalFile = writeGlobalOverride(home);
  const { deps, plan } = await familyPlanFor(repo, home, 'global');

  const out = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.equal(out.code, 0, out.stderr);
  assertFamilyWritten(globalFile.file);
  assert.equal(existsSync(join(repo, '.opencode', 'opencode-model-router.overrides.jsonc')), false);
  assert.equal(existsSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json')), false);
});

test('apply rejects a --scope that conflicts with the plan scope or is unknown', async () => {
  const repo = familyRepo();
  const home = familyHome();
  writeGlobalOverride(home);
  const { deps, plan } = await familyPlanFor(repo, home, 'both');

  const mismatch = await dispatch(['apply', '--from-plan', plan.hash, '--scope', 'repo'], deps);
  assert.notEqual(mismatch.code, 0);
  assert.match(mismatch.stderr, /scope/i);
  assert.equal(existsSync(join(repo, '.opencode', 'opencode-model-router.overrides.jsonc')), false);
  assert.equal(existsSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json')), true);

  const unknown = await dispatch(['apply', '--from-plan', plan.hash, '--scope', 'workspace'], deps);
  assert.equal(unknown.code, 2);
  assert.match(unknown.stderr, /unknown scope/);
});

test('apply family scope both rolls back the repo file when global write conflicts and keeps pending', async () => {
  const repo = familyRepo();
  const home = familyHome();
  const globalFile = writeGlobalOverride(home, { 'mycopilot-fe-mid': { fast: { model: 'github-copilot/econ' } } });
  const { deps, plan } = await familyPlanFor(repo, home, 'both');

  const out = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.notEqual(out.code, 0);
  assert.match(out.stderr, /preset already exists outside the managed region: mycopilot-fe-mid/);
  const repoFile = join(repo, '.opencode', 'opencode-model-router.overrides.jsonc');
  assert.equal(existsSync(repoFile), false);
  assert.equal(readFileSync(globalFile.file, 'utf8'), globalFile.text);
  assert.equal(existsSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json')), true);
});

test('apply family scope both restores a pre-existing repo file when global write conflicts', async () => {
  const repo = familyRepo();
  const home = familyHome();
  const repoFile = join(repo, '.opencode', 'opencode-model-router.overrides.jsonc');
  const original = '// repo override\n{\r\n  "handWritten": "keep-me"\r\n}\r\n';
  mkdirSync(join(repo, '.opencode'), { recursive: true });
  writeFileSync(repoFile, original, 'utf8');
  writeGlobalOverride(home, { 'mycopilot-fe-mid': { fast: { model: 'github-copilot/econ' } } });
  const { deps, plan } = await familyPlanFor(repo, home, 'both');

  const out = await dispatch(['apply', '--from-plan', plan.hash], deps);
  assert.notEqual(out.code, 0);
  assert.match(out.stderr, /preset already exists outside the managed region: mycopilot-fe-mid/);
  assert.equal(readFileSync(repoFile, 'utf8'), original);
  assert.equal(existsSync(join(repo, '.opencode', 'router-profiles', '.pending-plan.json')), true);
});

function scopePaths(repo, home) {
  return {
    repoOverride: join(repo, '.opencode', 'opencode-model-router.overrides.jsonc'),
    repoBaseline: join(repo, '.opencode', 'router-profiles', 'baseline', 'opencode-model-router.overrides.jsonc'),
    repoAbsent: join(repo, '.opencode', 'router-profiles', 'baseline', 'absent'),
    repoVersions: join(repo, '.opencode', 'router-profiles', 'versions'),
    globalOverride: join(home, '.config', 'opencode', 'opencode-model-router.overrides.jsonc'),
    globalBaseline: join(home, '.config', 'opencode', 'router-tune', 'baseline', 'opencode-model-router.overrides.jsonc'),
    globalAbsent: join(home, '.config', 'opencode', 'router-tune', 'baseline', 'absent'),
    globalVersions: join(home, '.config', 'opencode', 'router-tune', 'versions'),
  };
}

function scopeRepoAndHome() {
  const repo = mkdtempSync(join(tmpdir(), 'rt-scope-repo-'));
  mkdirSync(join(repo, '.git'), { recursive: true });
  const home = mkdtempSync(join(tmpdir(), 'rt-scope-home-'));
  return { repo, home, paths: scopePaths(repo, home) };
}

test('status --scope both and global resolve presets from the right override files', async () => {
  const { repo, home, paths } = scopeRepoAndHome();
  mkdirSync(join(repo, '.opencode'), { recursive: true });
  mkdirSync(join(home, '.config', 'opencode'), { recursive: true });
  writeFileSync(
    paths.repoOverride,
    '{\n  "presets": { "repo-only": { "fast": { "model": "opencode-go/deepseek-v4.1-flash" } } }\n}\n',
    'utf8',
  );
  writeFileSync(
    paths.globalOverride,
    '{\n  "presets": { "global-only": { "fast": { "model": "opencode-go/deepseek-v4.1-flash" } } }\n}\n',
    'utf8',
  );

  const bothOk = await dispatch(['status', '--scope', 'both', '--json'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: { activePreset: 'global-only' },
  });
  assert.equal(bothOk.code, 0, bothOk.stderr);
  const bothBody = JSON.parse(bothOk.stdout);
  assert.equal(bothBody.scope, 'both');
  assert.equal(bothBody.level, 'ok');

  const globalOk = await dispatch(['status', '--scope', 'global', '--json'], {
    homeDir: home,
    stateOverride: { activePreset: 'global-only' },
  });
  assert.equal(globalOk.code, 0, globalOk.stderr);
  assert.equal(JSON.parse(globalOk.stdout).level, 'ok');

  const globalHazard = await dispatch(['status', '--scope', 'global', '--json'], {
    homeDir: home,
    stateOverride: { activePreset: 'repo-only' },
  });
  assert.equal(globalHazard.code, 0, globalHazard.stderr);
  assert.equal(JSON.parse(globalHazard.stdout).level, 'hazard');

  const bothHuman = await dispatch(['status', '--scope', 'both'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: { activePreset: 'global-only' },
  });
  assert.equal(bothHuman.code, 0, bothHuman.stderr);
  assert.match(bothHuman.stdout, /^\[both\] ok:/);
});

test('status and revert reject an unknown scope with exit 2', async () => {
  const { repo, home } = scopeRepoAndHome();
  const status = await dispatch(['status', '--scope', 'workspace'], { repoRoot: repo, homeDir: home, stateOverride: {} });
  assert.equal(status.code, 2);
  assert.match(status.stderr, /unknown scope/);
  const revert = await dispatch(['revert', '--scope', 'workspace'], { repoRoot: repo, homeDir: home, stateOverride: {} });
  assert.equal(revert.code, 2);
  assert.match(revert.stderr, /unknown scope/);
});

test('revert --scope global restores the global version, baseline, or removes a never-existing override', async () => {
  const { repo, home, paths } = scopeRepoAndHome();
  mkdirSync(join(repo, '.opencode'), { recursive: true });
  writeFileSync(paths.repoOverride, '{"repo":true}\n', 'utf8');
  mkdirSync(join(home, '.config', 'opencode', 'router-tune', 'baseline'), { recursive: true });
  writeFileSync(paths.globalBaseline, '{"baseline":true}\n', 'utf8');
  writeFileSync(paths.globalOverride, '{"current":true}\n', 'utf8');

  const baselineOut = await dispatch(['revert', '--scope', 'global'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: {},
  });
  assert.equal(baselineOut.code, 0, baselineOut.stderr);
  assert.match(baselineOut.stdout, /to baseline/);
  assert.ok(baselineOut.stdout.includes(paths.globalOverride));
  assert.equal(readFileSync(paths.globalOverride, 'utf8'), '{"baseline":true}\n');
  assert.equal(readFileSync(paths.repoOverride, 'utf8'), '{"repo":true}\n');
  assert.ok(readdirSync(paths.globalVersions).some(n => n.includes('-pre-revert-baseline')));

  mkdirSync(paths.globalVersions, { recursive: true });
  writeFileSync(join(paths.globalVersions, '20260101-000000-mycopilot-fe-mid.jsonc'), '{"versioned":true}\n', 'utf8');
  writeFileSync(paths.globalOverride, '{"current":true}\n', 'utf8');
  const versionOut = await dispatch(['revert', 'mycopilot-fe-mid', '--scope', 'global'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: {},
  });
  assert.equal(versionOut.code, 0, versionOut.stderr);
  assert.match(versionOut.stdout, /restored mycopilot-fe-mid from 20260101-000000-mycopilot-fe-mid\.jsonc/);
  assert.equal(readFileSync(paths.globalOverride, 'utf8'), '{"versioned":true}\n');

  unlinkSync(paths.globalBaseline);
  mkdirSync(join(home, '.config', 'opencode', 'router-tune', 'baseline'), { recursive: true });
  writeFileSync(paths.globalAbsent, 'absent\n', 'utf8');
  writeFileSync(paths.globalOverride, '{"current":true}\n', 'utf8');
  const absentOut = await dispatch(['revert', '--scope', 'global'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: {},
  });
  assert.equal(absentOut.code, 0, absentOut.stderr);
  assert.match(absentOut.stdout, /removed/);
  assert.equal(existsSync(paths.globalOverride), false);
});

test('revert --scope both restores repo and global baselines and reports both paths', async () => {
  const { repo, home, paths } = scopeRepoAndHome();
  mkdirSync(join(repo, '.opencode', 'router-profiles', 'baseline'), { recursive: true });
  writeFileSync(paths.repoBaseline, '{"repoBaseline":true}\n', 'utf8');
  writeFileSync(paths.repoOverride, '{"repoCurrent":true}\n', 'utf8');
  mkdirSync(join(home, '.config', 'opencode', 'router-tune', 'baseline'), { recursive: true });
  writeFileSync(paths.globalBaseline, '{"globalBaseline":true}\n', 'utf8');
  writeFileSync(paths.globalOverride, '{"globalCurrent":true}\n', 'utf8');

  const out = await dispatch(['revert', '--scope', 'both'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: {},
  });
  assert.equal(out.code, 0, out.stderr);
  assert.equal(readFileSync(paths.repoOverride, 'utf8'), '{"repoBaseline":true}\n');
  assert.equal(readFileSync(paths.globalOverride, 'utf8'), '{"globalBaseline":true}\n');
  assert.ok(out.stdout.includes(`[repo] reverted ${paths.repoOverride} to baseline`));
  assert.ok(out.stdout.includes(`[global] reverted ${paths.globalOverride} to baseline`));
  assert.ok(out.stdout.includes('/router-reload'));
});

test('revert --scope both keeps the other target when one has nothing to revert', async () => {
  const { repo, home, paths } = scopeRepoAndHome();
  mkdirSync(join(repo, '.opencode', 'router-profiles', 'baseline'), { recursive: true });
  writeFileSync(paths.repoBaseline, '{"repoBaseline":true}\n', 'utf8');
  writeFileSync(paths.repoOverride, '{"repoCurrent":true}\n', 'utf8');
  mkdirSync(join(home, '.config', 'opencode'), { recursive: true });
  writeFileSync(paths.globalOverride, '{"globalCurrent":true}\n', 'utf8');

  const out = await dispatch(['revert', '--scope', 'both'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: {},
  });
  assert.equal(out.code, 0, out.stderr);
  assert.equal(readFileSync(paths.repoOverride, 'utf8'), '{"repoBaseline":true}\n');
  assert.equal(readFileSync(paths.globalOverride, 'utf8'), '{"globalCurrent":true}\n');
  assert.ok(out.stdout.includes(`[global] nothing to revert in ${paths.globalOverride}`));
});

test('revert --scope both or global refuses while the active preset would be removed', async () => {
  const { repo, home, paths } = scopeRepoAndHome();
  mkdirSync(join(repo, '.opencode'), { recursive: true });
  writeFileSync(paths.repoOverride, '{\n  "presets": { "repo-only": { "fast": { "model": "a" } } }\n}\n', 'utf8');
  mkdirSync(join(home, '.config', 'opencode'), { recursive: true });
  writeFileSync(paths.globalOverride, '{\n  "presets": { "mix-global-q10": { "fast": { "model": "a" } } }\n}\n', 'utf8');

  const bothOut = await dispatch(['revert', '--scope', 'both'], {
    repoRoot: repo,
    homeDir: home,
    stateOverride: { activePreset: 'mix-global-q10' },
  });
  assert.equal(bothOut.code, 3);
  assert.match(bothOut.stderr, /\/preset/);
  assert.equal(existsSync(paths.repoVersions), false);
  assert.equal(existsSync(paths.globalVersions), false);
  assert.match(readFileSync(paths.globalOverride, 'utf8'), /mix-global-q10/);

  const globalOut = await dispatch(['revert', 'mix-global-q10', '--scope', 'global'], {
    homeDir: home,
    stateOverride: { activePreset: 'mix-global-q10' },
  });
  assert.equal(globalOut.code, 3);
  assert.match(globalOut.stderr, /\/preset/);
});
