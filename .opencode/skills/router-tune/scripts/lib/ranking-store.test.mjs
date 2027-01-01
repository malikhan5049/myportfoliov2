import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { saveRanking, loadLatestRanking, resolveRankingForPlan, findFreshDailyRefresh } from './ranking-store.mjs';

const snap = (fetchedAt, measured = true) => ({
  version: 2,
  fetchedAt,
  measured,
  offline: false,
  sources: [{ name: 'lmarena', status: measured ? 'ok' : 'error' }],
  inputs: { lmarena: { status: 'ok', configs: {} }, livebench: { status: 'error', items: [] } },
  rows: [
    {
      id: 'm',
      rank: 90,
      focusWeights: { ui: 0, general: 1, backend: 0 },
      notes: '',
      updated: fetchedAt.slice(0, 10),
      sources: ['lmarena'],
      basis: 'lmarena-webdev',
    },
  ],
  unranked: [],
  warnings: [],
});

test('saveRanking writes atomically and loadLatestRanking returns newest', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-rank-'));
  saveRanking(dir, snap('2026-12-14T10:00:00.000Z'), { now: () => new Date('2026-12-14T10:00:00Z') });
  const second = saveRanking(dir, snap('2026-12-15T10:00:00.000Z'), { now: () => new Date('2026-12-15T10:00:00Z') });
  const loaded = loadLatestRanking(dir);
  assert.equal(loaded.path, second.path);
  assert.equal(loaded.sha256, second.sha256);
  assert.equal(loaded.snapshot.version, 2);
  assert.equal(loaded.snapshot.rows[0].rank, 90);
});

test('corrupt newest snapshot fails loudly; temp files are ignored', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-rank-'));
  saveRanking(dir, snap('2026-12-14T10:00:00.000Z'), { now: () => new Date('2026-12-14T10:00:00Z') });
  writeFileSync(join(dir, 'ranking-20261215-100000.json'), '{not json', 'utf8');
  writeFileSync(join(dir, '.ranking-20261215-100001.json.tmp'), 'partial', 'utf8');
  assert.throws(() => loadLatestRanking(dir), /invalid ranking snapshot/);
});

test('v1 snapshots and legacy catalog fields are rejected', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-rank-'));
  assert.throws(() => saveRanking(dir, { ...snap('2026-12-15T10:00:00.000Z'), version: 1 }), /version must be 2/);
  assert.throws(() => saveRanking(dir, { ...snap('2026-12-15T10:00:00.000Z'), catalogPath: 'catalog.json' }), /catalogPath/);
  assert.throws(() => saveRanking(dir, { ...snap('2026-12-15T10:00:00.000Z'), catalogSha256: 'abc' }), /catalogSha256/);
  writeFileSync(join(dir, 'ranking-20261215-100000.json'), JSON.stringify({ ...snap('2026-12-15T10:00:00.000Z'), version: 1 }), 'utf8');
  assert.throws(() => loadLatestRanking(dir), /version must be 2/);
});

test('missing/stale/unmeasured ranking is refused online, bundled allowed only offline', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-rank-'));
  const bundled = join(dir, 'quality-ranking.md');
  writeFileSync(
    bundled,
    '| id | rank | ui | general | backend | updated |\n| --- | --- | --- | --- | --- | --- |\n| m | 50 | 0 | 0 | 0 | 2026-12-13 |\n',
    'utf8',
  );
  const now = () => new Date('2026-12-15T10:00:00Z');
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /refresh/);
  const fallback = resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, offline: true, now });
  assert.equal(fallback.freshness, 'bundled');
  assert.equal(fallback.rows[0].rank, 50);

  saveRanking(dir, snap('2026-12-14T09:00:00.000Z'), { now: () => new Date('2026-12-14T09:00:00Z') });
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /stale/);
  assert.equal(resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, offline: true, now }).freshness, 'offline');

  saveRanking(dir, snap('2026-12-15T09:00:00.000Z', false), { now: () => new Date('2026-12-15T09:00:00Z') });
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /refresh/);
});

test('findFreshDailyRefresh returns fresh measured online v2 snapshot without any catalog', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-'));
  const saved = saveRanking(dir, snap('2026-12-15T08:00:00.000Z'), { now: () => new Date('2026-12-15T08:00:00Z') });
  const result = findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') });
  assert.ok(result);
  assert.equal(result.snapshotPath, saved.path);
  assert.equal(result.rankingSha256, saved.sha256);
  assert.equal(result.catalogPath, undefined);
  assert.equal(result.snapshot.version, 2);
  assert.equal(result.snapshot.catalogPath, undefined);
  assert.equal(result.snapshot.catalogSha256, undefined);
  assert.ok(Math.abs(result.ageHours - 2) < 1e-9);
});

test('findFreshDailyRefresh ignores provider catalog files', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-catalogs-'));
  saveRanking(dir, snap('2026-12-15T08:00:00.000Z'), { now: () => new Date('2026-12-15T08:00:00Z') });
  writeFileSync(join(dir, 'catalog-opencode-go-20261215-090000.json'), '{not json', 'utf8');
  const result = findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') });
  assert.ok(result);
  assert.equal(result.catalogPath, undefined);
});

test('findFreshDailyRefresh returns null once the snapshot is older than 24h', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-'));
  saveRanking(dir, snap('2026-12-14T09:00:00.000Z'), { now: () => new Date('2026-12-14T09:00:00Z') });
  assert.equal(findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') }), null);
});

test('findFreshDailyRefresh returns null for offline or unmeasured snapshots', () => {
  for (const overrides of [{ offline: true }, { measured: false }]) {
    const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-'));
    saveRanking(dir, { ...snap('2026-12-15T08:00:00.000Z'), ...overrides }, { now: () => new Date('2026-12-15T08:00:00Z') });
    assert.equal(findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') }), null);
  }
});

test('findFreshDailyRefresh returns null when the newest snapshot is invalid or v1', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-invalid-'));
  writeFileSync(join(dir, 'ranking-20261215-080000.json'), JSON.stringify(snap('2026-12-15T08:00:00.000Z')), 'utf8');
  const now = () => new Date('2026-12-15T10:00:00Z');
  assert.ok(findFreshDailyRefresh(dir, { now }));
  writeFileSync(join(dir, 'ranking-20261215-090000.json'), JSON.stringify({ ...snap('2026-12-15T09:00:00.000Z'), version: 1 }), 'utf8');
  assert.equal(findFreshDailyRefresh(dir, { now }), null);
  writeFileSync(join(dir, 'ranking-20261215-100000.json'), '{not json', 'utf8');
  assert.equal(findFreshDailyRefresh(dir, { now }), null);
});

test('findFreshDailyRefresh treats a future fetchedAt as fresh', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-'));
  saveRanking(dir, snap('2026-12-15T11:00:00.000Z'), { now: () => new Date('2026-12-15T11:00:00Z') });
  const result = findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') });
  assert.ok(result);
  assert.equal(result.snapshot.fetchedAt, '2026-12-15T11:00:00.000Z');
});

test('findFreshDailyRefresh rejects a degenerate far-future fetchedAt', () => {
  const dir = mkdtempSync(join(tmpdir(), 'rt-fresh-'));
  saveRanking(dir, snap('2036-12-15T10:00:00.000Z'), { now: () => new Date('2036-12-15T10:00:00Z') });
  assert.equal(findFreshDailyRefresh(dir, { now: () => new Date('2026-12-15T10:00:00Z') }), null);
});
