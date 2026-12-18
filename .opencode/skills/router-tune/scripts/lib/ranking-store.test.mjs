import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { saveRanking, loadLatestRanking, resolveRankingForPlan, findFreshDailyRefresh } from "./ranking-store.mjs";
import { saveCatalog, catalogSha256 } from "./catalog.mjs";

const CATALOG_FETCHED_AT = "2026-12-14T10:00:00.000Z";
const CATALOG_SHA = catalogSha256({ fetchedAt: CATALOG_FETCHED_AT, models: [] });

const snap = (fetchedAt, measured = true) => ({
  version: 1, fetchedAt, measured, offline: false, catalogSha256: CATALOG_SHA,
  sources: [{ name: "artificial-analysis", status: measured ? "ok" : "error" }],
  inputs: { aa: { status: "ok", items: [] }, lmarena: { status: "error", configs: {} } },
  rows: [{ id: "m", rank: 90, focusWeights: { ui: 0, general: 1, backend: 0 }, notes: "", updated: fetchedAt.slice(0, 10), sources: ["artificial-analysis"], basis: "aa-intelligence" }],
  unranked: [], warnings: [],
});

test("saveRanking writes atomically and loadLatestRanking returns newest", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-rank-"));
  saveRanking(dir, snap("2026-12-14T10:00:00.000Z"), { now: () => new Date("2026-12-14T10:00:00Z") });
  const second = saveRanking(dir, snap("2026-12-15T10:00:00.000Z"), { now: () => new Date("2026-12-15T10:00:00Z") });
  const loaded = loadLatestRanking(dir);
  assert.equal(loaded.path, second.path);
  assert.equal(loaded.sha256, second.sha256);
  assert.equal(loaded.snapshot.rows[0].rank, 90);
});

test("corrupt newest snapshot fails loudly; temp files are ignored", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-rank-"));
  saveRanking(dir, snap("2026-12-14T10:00:00.000Z"), { now: () => new Date("2026-12-14T10:00:00Z") });
  writeFileSync(join(dir, "ranking-20261215-100000.json"), "{not json", "utf8");
  writeFileSync(join(dir, ".ranking-20261215-100001.json.tmp"), "partial", "utf8");
  assert.throws(() => loadLatestRanking(dir), /invalid ranking snapshot/);
});

test("missing/stale/unmeasured ranking is refused online, bundled allowed only offline", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-rank-"));
  const bundled = join(dir, "quality-ranking.md");
  writeFileSync(bundled, "| id | rank | ui | general | backend | updated |\n| --- | --- | --- | --- | --- | --- |\n| m | 50 | 0 | 0 | 0 | 2026-12-13 |\n", "utf8");
  const now = () => new Date("2026-12-15T10:00:00Z");
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /refresh/);
  const fallback = resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, offline: true, now });
  assert.equal(fallback.freshness, "bundled");
  assert.equal(fallback.rows[0].rank, 50);

  saveRanking(dir, snap("2026-12-14T09:00:00.000Z"), { now: () => new Date("2026-12-14T09:00:00Z") });
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /stale/);
  assert.equal(resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, offline: true, now }).freshness, "offline");

  saveRanking(dir, snap("2026-12-15T09:00:00.000Z", false), { now: () => new Date("2026-12-15T09:00:00Z") });
  assert.throws(() => resolveRankingForPlan({ profilesDir: dir, bundledFile: bundled, now }), /refresh/);
});

function writeCatalog(dir, sha256 = CATALOG_SHA) {
  return saveCatalog(dir, { fetchedAt: CATALOG_FETCHED_AT, sha256, models: [] });
}

test("findFreshDailyRefresh returns fresh measured online snapshot with matching catalog", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
  const saved = saveRanking(dir, snap("2026-12-15T08:00:00.000Z"), { now: () => new Date("2026-12-15T08:00:00Z") });
  const catalogPath = writeCatalog(dir);
  const result = findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") });
  assert.ok(result);
  assert.equal(result.snapshotPath, saved.path);
  assert.equal(result.rankingSha256, saved.sha256);
  assert.equal(result.catalogPath, catalogPath);
  assert.ok(Math.abs(result.ageHours - 2) < 1e-9);
});

test("findFreshDailyRefresh returns null once the snapshot is older than 24h", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
  saveRanking(dir, snap("2026-12-14T09:00:00.000Z"), { now: () => new Date("2026-12-14T09:00:00Z") });
  writeCatalog(dir);
  assert.equal(findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") }), null);
});

test("findFreshDailyRefresh returns null for offline or unmeasured snapshots", () => {
  for (const overrides of [{ offline: true }, { measured: false }]) {
    const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
    saveRanking(dir, { ...snap("2026-12-15T08:00:00.000Z"), ...overrides }, { now: () => new Date("2026-12-15T08:00:00Z") });
    writeCatalog(dir);
    assert.equal(findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") }), null);
  }
});

test("findFreshDailyRefresh returns null when catalog is missing or not intact", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
  saveRanking(dir, snap("2026-12-15T08:00:00.000Z"), { now: () => new Date("2026-12-15T08:00:00Z") });
  const now = () => new Date("2026-12-15T10:00:00Z");
  assert.equal(findFreshDailyRefresh(dir, { now }), null);
  writeCatalog(dir, "different");
  assert.equal(findFreshDailyRefresh(dir, { now }), null);
});

test("findFreshDailyRefresh keeps skipping when a newer valid catalog differs from the snapshot", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-catalog-change-"));
  saveRanking(dir, snap("2026-12-15T08:00:00.000Z"), { now: () => new Date("2026-12-15T08:00:00Z") });
  const newer = {
    fetchedAt: "2026-12-15T09:00:00.000Z",
    models: [{ id: "m", name: "M", inUsd: 0.2, outUsd: 0.6, blendUsd: 0.5 }],
  };
  const catalogPath = saveCatalog(dir, { ...newer, sha256: catalogSha256(newer) });
  const result = findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") });
  assert.ok(result);
  assert.equal(result.snapshot.catalogSha256, CATALOG_SHA);
  assert.equal(result.catalogPath, catalogPath);
});

test("findFreshDailyRefresh returns null when catalog content is tampered but stored sha is unchanged", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-tamper-"));
  const models = [{ id: "m", name: "M", inUsd: 0.1, outUsd: 0.4, blendUsd: 0.325 }];
  const content = { fetchedAt: CATALOG_FETCHED_AT, models };
  const sha = catalogSha256(content);
  const catalogPath = saveCatalog(dir, { ...content, sha256: sha });
  saveRanking(dir, { ...snap("2026-12-15T08:00:00.000Z"), catalogSha256: sha }, { now: () => new Date("2026-12-15T08:00:00Z") });
  const now = () => new Date("2026-12-15T10:00:00Z");
  assert.ok(findFreshDailyRefresh(dir, { now }));

  const tampered = JSON.parse(readFileSync(catalogPath, "utf8"));
  tampered.models[0].inUsd = 999;
  writeFileSync(catalogPath, `${JSON.stringify(tampered, null, 2)}\n`, "utf8");
  assert.equal(findFreshDailyRefresh(dir, { now }), null);
});

test("findFreshDailyRefresh treats a future fetchedAt as fresh", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
  saveRanking(dir, snap("2026-12-15T11:00:00.000Z"), { now: () => new Date("2026-12-15T11:00:00Z") });
  writeCatalog(dir);
  const result = findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") });
  assert.ok(result);
  assert.equal(result.snapshot.fetchedAt, "2026-12-15T11:00:00.000Z");
});

test("findFreshDailyRefresh rejects a degenerate far-future fetchedAt", () => {
  const dir = mkdtempSync(join(tmpdir(), "rt-fresh-"));
  saveRanking(dir, snap("2036-12-15T10:00:00.000Z"), { now: () => new Date("2036-12-15T10:00:00Z") });
  writeCatalog(dir);
  assert.equal(findFreshDailyRefresh(dir, { now: () => new Date("2026-12-15T10:00:00Z") }), null);
});
