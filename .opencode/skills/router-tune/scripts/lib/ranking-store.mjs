import { createHash } from "node:crypto";
import { existsSync, mkdirSync, readFileSync, readdirSync, renameSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { parseRankingTable } from "./rank.mjs";
import { validateSnapshot } from "./rank-refresh.mjs";
import { catalogSha256, loadLatestCatalog } from "./catalog.mjs";

const RANKING_FILE_RE = /^ranking-\d{8}-\d{6}\.json$/;
const HOUR_MS = 3600000;

const sha256 = (raw) => createHash("sha256").update(raw, "utf8").digest("hex");

function stampOf(date) {
  return date.toISOString().replace(/[-:]/g, "").replace("T", "-").slice(0, 15);
}

export function saveRanking(dir, snapshot, { now = () => new Date() } = {}) {
  validateSnapshot(snapshot);
  const nowDate = typeof now === "function" ? now() : now;
  const date = nowDate instanceof Date ? nowDate : new Date(nowDate);
  const filename = `ranking-${stampOf(date)}.json`;
  const raw = JSON.stringify(snapshot, null, 2);
  mkdirSync(dir, { recursive: true });
  const target = join(dir, filename);
  const tmp = join(dir, `.${filename}.tmp`);
  writeFileSync(tmp, raw, "utf8");
  renameSync(tmp, target);
  return { path: target, sha256: sha256(raw) };
}

export function loadLatestRanking(dir) {
  if (!dir || !existsSync(dir)) return null;
  const files = readdirSync(dir).filter((name) => RANKING_FILE_RE.test(name)).sort().reverse();
  if (files.length === 0) return null;
  const path = join(dir, files[0]);
  const raw = readFileSync(path, "utf8");
  let snapshot;
  try {
    snapshot = JSON.parse(raw);
    validateSnapshot(snapshot);
  } catch (error) {
    throw new Error(`invalid ranking snapshot ${path}: ${error.message}`);
  }
  return { path, raw, snapshot, sha256: sha256(raw) };
}

export function findFreshDailyRefresh(dir, { now = () => new Date(), maxAgeHours = 24 } = {}) {
  try {
    const loaded = loadLatestRanking(dir);
    if (!loaded) return null;
    const latestCatalog = loadLatestCatalog(dir);
    if (!latestCatalog?.catalog) return null;
    const snapshot = loaded.snapshot;
    if (snapshot.measured !== true || snapshot.offline !== false) return null;
    const nowDate = typeof now === "function" ? now() : now;
    const date = nowDate instanceof Date ? nowDate : new Date(nowDate);
    const ageHours = (date.getTime() - Date.parse(snapshot.fetchedAt)) / HOUR_MS;
    if (!Number.isFinite(ageHours) || ageHours > maxAgeHours || ageHours < -maxAgeHours) return null;
    const catalog = latestCatalog.catalog;
    if (typeof catalog.fetchedAt !== "string" || !Array.isArray(catalog.models)) return null;
    const recomputed = catalogSha256({ fetchedAt: catalog.fetchedAt, models: catalog.models });
    if (recomputed !== catalog.sha256) return null;
    const catalogPath =
      typeof snapshot.catalogPath === "string" && snapshot.catalogPath
        ? snapshot.catalogPath
        : latestCatalog.path;
    return {
      snapshotPath: loaded.path,
      rankingSha256: loaded.sha256,
      snapshot,
      catalogPath,
      ageHours,
    };
  } catch {
    return null;
  }
}

function overlayFile(dir) {
  return join(dir, "ranking-overlay.json");
}

export function currentOverlaySha256(dir) {
  const file = overlayFile(dir);
  if (!existsSync(file)) return null;
  return sha256(readFileSync(file, "utf8"));
}

function parseOverlay(raw, file) {
  const fail = (reason) => {
    throw new Error(`invalid ranking overlay ${file}: ${reason}`);
  };
  let parsed;
  try {
    parsed = JSON.parse(raw);
  } catch (error) {
    fail(error.message);
  }
  if (!parsed || typeof parsed !== "object" || !Array.isArray(parsed.rows)) fail("rows must be an array");
  for (const row of parsed.rows) {
    if (!row || typeof row.id !== "string" || !row.id) fail("row id must be a non-empty string");
    if (row.rank !== undefined && (typeof row.rank !== "number" || !Number.isFinite(row.rank) || row.rank < 0 || row.rank > 99)) {
      fail(`rank must be 0..99 for ${row.id}`);
    }
    for (const flag of ["ui", "general", "backend"]) {
      if (row[flag] !== undefined && typeof row[flag] !== "number" && typeof row[flag] !== "boolean") {
        fail(`${flag} must be numeric or boolean for ${row.id}`);
      }
      if (typeof row[flag] === "number" && !Number.isFinite(row[flag])) fail(`${flag} must be finite for ${row.id}`);
    }
  }
  return parsed;
}

export function loadOverlayWithSha256(dir) {
  const file = overlayFile(dir);
  if (!existsSync(file)) return { overlay: null, sha256: null };
  const raw = readFileSync(file, "utf8");
  return { overlay: parseOverlay(raw, file), sha256: sha256(raw) };
}

export function loadOverlay(dir) {
  return loadOverlayWithSha256(dir).overlay;
}

export function resolveRankingForPlan({
  profilesDir,
  bundledFile,
  offline = false,
  now = () => new Date(),
}) {
  const loaded = loadLatestRanking(profilesDir);
  if (loaded) {
    const nowDate = typeof now === "function" ? now() : now;
    const date = nowDate instanceof Date ? nowDate : new Date(nowDate);
    const ageHours = (date.getTime() - Date.parse(loaded.snapshot.fetchedAt)) / HOUR_MS;
    const common = {
      rows: loaded.snapshot.rows,
      source: loaded.path,
      sha256: loaded.sha256,
      unranked: loaded.snapshot.unranked ?? [],
      fetchedAt: loaded.snapshot.fetchedAt,
      warnings: loaded.snapshot.warnings ?? [],
    };
    if (loaded.snapshot.measured && Number.isFinite(ageHours) && ageHours <= 24) {
      return { ...common, freshness: "fresh" };
    }
    if (offline && Number.isFinite(ageHours) && ageHours <= 168) {
      return { ...common, freshness: "offline" };
    }
    throw new Error(
      loaded.snapshot.measured
        ? "ranking is stale: run profile.mjs refresh first"
        : "ranking is not measured-fresh: run profile.mjs refresh first",
    );
  }
  if (offline && bundledFile && existsSync(bundledFile)) {
    const raw = readFileSync(bundledFile, "utf8");
    return {
      rows: parseRankingTable(raw),
      source: bundledFile,
      sha256: sha256(raw),
      freshness: "bundled",
      unranked: [],
      fetchedAt: null,
      warnings: ["using bundled quality-ranking.md (offline)"],
    };
  }
  throw new Error("no fresh ranking: run profile.mjs refresh first");
}
