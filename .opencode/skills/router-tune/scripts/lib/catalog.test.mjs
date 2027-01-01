import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import {
  blendUsd,
  normalizeItems,
  resolveConfigId,
  catalogSha256,
  fetchCatalogs,
  saveProviderCatalog,
  loadLatestProviderCatalog,
} from './catalog.mjs';

const payload = JSON.parse(readFileSync(new URL('../../fixtures/catalog-sample.json', import.meta.url)));

test('normalises an OpenAI-shaped list into Model records', () => {
  const models = normalizeItems('opencode-go', payload);
  const m = models.find(x => x.id === 'deepseek-v4.1-flash');
  assert.equal(m.configId, 'opencode-go/deepseek-v4.1-flash');
  assert.equal(m.provider, 'opencode-go');
  assert.equal(m.context, 128000);
  assert.equal(m.inUsd, 0.12);
  assert.equal(m.outUsd, 0.48);
  assert.equal(m.monthlyUsage, 15);
  assert.equal(m.family, 'deepseek');
  assert.deepEqual(m.outputModalities, ['text']);
  assert.equal(m.reasoningEffort, null);
  assert.equal(m.structuredOutput, null);
  assert.equal(m.openWeights, null);
  assert.equal(m.knowledge, null);
});

test('retains extra raw metadata fields with safe defaults', () => {
  const payload2 = {
    data: [
      {
        id: 'meta-model',
        type: 'chat',
        name: 'Meta Model',
        limit: { context: 200000 },
        modalities: { input: ['text', 'image'], output: ['text', 'image'] },
        capabilities: {
          tools: { supported: true },
          reasoning: { supported: true, effort: ['low', 'medium', 'high'] },
          structured_output: true,
        },
        open_weights: false,
        knowledge: '2025-06',
        family: 'meta',
        cost: { text: { input: { price: 1 }, output: { price: 2 } } },
      },
    ],
  };
  const m = normalizeItems('opencode-go', payload2)[0];
  assert.deepEqual(m.modalities, ['text', 'image']);
  assert.deepEqual(m.outputModalities, ['text', 'image']);
  assert.equal(m.reasoning, true);
  assert.deepEqual(m.reasoningEffort, ['low', 'medium', 'high']);
  assert.equal(m.structuredOutput, true);
  assert.equal(m.openWeights, false);
  assert.equal(m.knowledge, '2025-06');
  assert.equal(m.family, 'meta');
});

test('blended cost weights output at 75%', () => {
  assert.equal(blendUsd({ inUsd: 0.3, outUsd: 1.2 }), 0.975);
});

test('free models blend to zero', () => {
  assert.equal(blendUsd({ inUsd: 0, outUsd: 0 }), 0);
});

test('skips non-chat items', () => {
  const models = normalizeItems('opencode', payload);
  assert.equal(
    models.some(x => x.id === 'grok-imagine-image-2.0'),
    false,
  );
});

test('sha256 is stable across key order', () => {
  assert.equal(catalogSha256({ a: 1, b: 2 }), catalogSha256({ b: 2, a: 1 }));
});

test('resolveConfigId keeps the provider prefix exactly once', () => {
  assert.equal(resolveConfigId('opencode-go', 'glm-5.3'), 'opencode-go/glm-5.3');
});

test('fetchCatalogs rejects a catalog that came back without any prices', async () => {
  const noPrices = { object: 'list', data: [{ id: 'x', type: 'chat', limit: { context: 1000 }, cost: {} }] };
  const fetchImpl = async () => ({ ok: true, json: async () => noPrices });
  await assert.rejects(() => fetchCatalogs({ fetchImpl }), /price/i);
});

test('captures privacy flags so training models can be excluded', () => {
  const payload2 = {
    data: [
      {
        id: 'm',
        type: 'chat',
        cost: { text: { input: { price: 1 }, output: { price: 1 } } },
        go: { monthly_usage: { go: 10 }, training: true, zdr: false, limited_regions: true },
      },
    ],
  };
  const m = normalizeItems('opencode-go', payload2)[0];
  assert.equal(m.training, true);
  assert.equal(m.zdr, false);
  assert.equal(m.limitedRegions, true);
});

function withTmpDir(fn) {
  const dir = mkdtempSync(join(tmpdir(), 'router-catalog-test-'));
  try {
    return fn(dir);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

function sampleCatalog(provider, fetchedAt) {
  const model = {
    provider,
    id: 'm1',
    configId: `${provider}/m1`,
    name: 'M1',
    inUsd: 1,
    outUsd: 2,
    blendUsd: blendUsd({ inUsd: 1, outUsd: 2 }),
  };
  const models = [model];
  return { fetchedAt, models, sha256: catalogSha256({ fetchedAt, models }) };
}

test('saveProviderCatalog writes a provider-scoped filename and round-trips through loadLatestProviderCatalog', () => {
  withTmpDir(dir => {
    const fetchedAt = '2026-01-02T03:04:05.000Z';
    const path = saveProviderCatalog(dir, 'opencode-go', sampleCatalog('opencode-go', fetchedAt));
    assert.equal(path, join(dir, 'catalog-opencode-go-20260102-030405.json'));
    assert.deepEqual(readdirSync(dir), ['catalog-opencode-go-20260102-030405.json']);

    const loaded = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.notEqual(loaded, null);
    assert.equal(loaded.path, path);
    assert.equal(loaded.catalog.fetchedAt, fetchedAt);
    assert.equal(loaded.catalog.models.length, 1);
    assert.equal(loaded.catalog.models[0].configId, 'opencode-go/m1');
    assert.equal(loaded.intact, true);
    assert.equal(loaded.storedSha256, loaded.catalog.sha256);
    assert.equal(typeof loaded.ageHours, 'number');
  });
});

test('saveProviderCatalog derives the stamp from the now option when fetchedAt is absent', () => {
  withTmpDir(dir => {
    const now = () => new Date('2026-05-06T07:08:09.000Z');
    const path = saveProviderCatalog(dir, 'opencode', { models: [] }, { now });
    assert.equal(path, join(dir, 'catalog-opencode-20260506-070809.json'));
    const loaded = loadLatestProviderCatalog(dir, 'opencode');
    assert.equal(loaded.catalog.fetchedAt, '2026-05-06T07:08:09.000Z');
    assert.equal(loaded.intact, true);
  });
});

test('loadLatestProviderCatalog picks the newest file for the same provider', () => {
  withTmpDir(dir => {
    saveProviderCatalog(dir, 'opencode-go', sampleCatalog('opencode-go', '2026-01-01T00:00:00.000Z'));
    saveProviderCatalog(dir, 'opencode-go', sampleCatalog('opencode-go', '2026-03-01T00:00:00.000Z'));
    saveProviderCatalog(dir, 'opencode-go', sampleCatalog('opencode-go', '2026-02-01T00:00:00.000Z'));

    const loaded = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.equal(loaded.catalog.fetchedAt, '2026-03-01T00:00:00.000Z');
    assert.equal(loaded.path, join(dir, 'catalog-opencode-go-20260301-000000.json'));
  });
});

test('loadLatestProviderCatalog matches only the requested provider (provider-anchored regex)', () => {
  withTmpDir(dir => {
    // "opencode-go" has a newer stamp than "opencode", so an unanchored prefix
    // match would hand the opencode-go file to the "opencode" provider.
    saveProviderCatalog(dir, 'opencode', sampleCatalog('opencode', '2026-01-01T00:00:00.000Z'));
    saveProviderCatalog(dir, 'opencode-go', sampleCatalog('opencode-go', '2026-06-01T00:00:00.000Z'));

    const opencode = loadLatestProviderCatalog(dir, 'opencode');
    assert.equal(opencode.path, join(dir, 'catalog-opencode-20260101-000000.json'));
    assert.equal(opencode.catalog.fetchedAt, '2026-01-01T00:00:00.000Z');

    const go = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.equal(go.path, join(dir, 'catalog-opencode-go-20260601-000000.json'));
    assert.equal(go.catalog.fetchedAt, '2026-06-01T00:00:00.000Z');

    // A provider with no files (even though its id is a prefix of existing ones) loads nothing.
    saveProviderCatalog(dir, 'copilot-x', sampleCatalog('copilot-x', '2026-01-01T00:00:00.000Z'));
    assert.equal(loadLatestProviderCatalog(dir, 'copilot'), null);
  });
});

test('saveProviderCatalog and loadLatestProviderCatalog reject invalid provider ids', () => {
  withTmpDir(dir => {
    for (const bad of ['', 'OpenCode', 'opencode/go', 'opencode go', '../escape', '-leading', 'a.b', 'go*']) {
      assert.throws(
        () => saveProviderCatalog(dir, bad, sampleCatalog('opencode-go', '2026-01-01T00:00:00.000Z')),
        /invalid provider id/,
        `save should reject ${JSON.stringify(bad)}`,
      );
      assert.throws(() => loadLatestProviderCatalog(dir, bad), /invalid provider id/, `load should reject ${JSON.stringify(bad)}`);
    }
    assert.deepEqual(readdirSync(dir), []);
  });
});

test('loadLatestProviderCatalog reports intact=false when stored content is tampered with', () => {
  withTmpDir(dir => {
    const catalog = sampleCatalog('opencode-go', '2026-01-01T00:00:00.000Z');
    const path = saveProviderCatalog(dir, 'opencode-go', catalog);

    const parsed = JSON.parse(readFileSync(path, 'utf8'));
    assert.equal(parsed.sha256, catalog.sha256);
    parsed.models[0].inUsd = 999;
    writeFileSync(path, `${JSON.stringify(parsed, null, 2)}\n`, 'utf8');

    const loaded = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.equal(loaded.intact, false);
    assert.equal(loaded.storedSha256, catalog.sha256);
    assert.notEqual(loaded.catalog.sha256, loaded.storedSha256);
    assert.equal(loaded.catalog.models[0].inUsd, 999);
  });
});

test('loadLatestProviderCatalog reports intact=false when a stored sha256 is missing or wrong', () => {
  withTmpDir(dir => {
    const catalog = sampleCatalog('opencode-go', '2026-01-01T00:00:00.000Z');
    const path = saveProviderCatalog(dir, 'opencode-go', catalog);

    const parsed = JSON.parse(readFileSync(path, 'utf8'));
    delete parsed.sha256;
    writeFileSync(path, `${JSON.stringify(parsed, null, 2)}\n`, 'utf8');
    const missing = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.equal(missing.intact, false);
    assert.equal(missing.storedSha256, null);

    writeFileSync(path, `${JSON.stringify({ ...parsed, sha256: 'deadbeef' }, null, 2)}\n`, 'utf8');
    const wrong = loadLatestProviderCatalog(dir, 'opencode-go');
    assert.equal(wrong.intact, false);
    assert.equal(wrong.storedSha256, 'deadbeef');
  });
});

test('loadLatestProviderCatalog returns null for a missing directory or a directory with no matching catalog', () => {
  withTmpDir(dir => {
    assert.equal(loadLatestProviderCatalog(join(dir, 'does-not-exist'), 'opencode-go'), null);
    assert.equal(loadLatestProviderCatalog(dir, 'opencode-go'), null);

    writeFileSync(join(dir, 'catalog-unrelated-20260101-000000.json'), '{}', 'utf8');
    assert.equal(loadLatestProviderCatalog(dir, 'opencode-go'), null);
  });
});
