import { createHash } from "node:crypto";
import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, unlinkSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { fetchCatalogs, loadLatestCatalog, saveCatalog, catalogSha256 } from "./lib/catalog.mjs";
import { parseRankingTable } from "./lib/rank.mjs";
import { fetchLmArena } from "./lib/lmarena.mjs";
import { fetchLivebench } from "./lib/livebench.mjs";
import { fetchBenchlm } from "./lib/benchlm.mjs";
import { fetchSwebenchMultilingual } from "./lib/swebench-multilingual.mjs";
import { scoreSnapshot } from "./lib/rank-refresh.mjs";
import { CAPABILITY_DIMENSIONS, capabilityCoverage } from "./lib/capabilities.mjs";
import { formatGoLimit } from "./lib/go-limits.mjs";
import { findFreshDailyRefresh, loadLatestRanking, loadOverlayWithSha256, resolveRankingForPlan, saveRanking } from "./lib/ranking-store.mjs";
import { buildPlan, planHash } from "./lib/plan.mjs";
import { findRepoRoot, projectPaths } from "./lib/repo.mjs";
import { readPresetSources } from "./lib/merge.mjs";
import { applyPlan, snapshot } from "./lib/profile-file.mjs";
import { parseJsonc } from "./lib/jsonc.mjs";
import { assessHazard, readGlobalState } from "./lib/state.mjs";

const HERE = dirname(fileURLToPath(import.meta.url));
const RANKING_FILE = join(HERE, "..", "references", "quality-ranking.md");
const FIXTURE_CATALOG = join(HERE, "..", "fixtures", "catalog-sample.json");

const USAGE = `usage:
  profile.mjs refresh [--offline] [--force] [--json]
  profile.mjs catalog [--offline]
  profile.mjs capabilities [--json] [--sort rank|general|reasoning|backend|frontend|multimodal|agentic]
  profile.mjs plan "<request>" [--tier medium] [--pct 30] [--focus ui] [--json]
  profile.mjs apply --from-plan <hash>
  profile.mjs status [--json]
  profile.mjs list
  profile.mjs revert [preset]`;

function flag(argv, name, fallback = null) {
  const index = argv.indexOf(`--${name}`);
  return index === -1 ? fallback : argv[index + 1];
}

function has(argv, name) {
  return argv.includes(`--${name}`);
}

function stamp() {
  const now = new Date();
  const pad = (n) => String(n).padStart(2, "0");
  return `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}-${pad(now.getHours())}${pad(now.getMinutes())}${pad(now.getSeconds())}`;
}

function loadCatalog(deps, paths) {
  if (deps.catalogOverride) return deps.catalogOverride;
  if (deps.dryRun) {
    if (!existsSync(FIXTURE_CATALOG)) throw new Error("dry run needs fixtures/catalog-sample.json");
    return { models: [], fetchedAt: "fixture", sha256: "fixture" };
  }
  return null;
}

const CATALOG_MAX_AGE_HOURS = 24;
const HOUR_MS = 3600000;

function nowDate(now) {
  const value = typeof now === "function" ? now() : now;
  return value instanceof Date ? value : new Date(value ?? Date.now());
}

function cachedCatalogAgeHours(catalog, now) {
  const fetched = Date.parse(catalog?.fetchedAt);
  if (!Number.isFinite(fetched)) return Infinity;
  return (nowDate(now).getTime() - fetched) / HOUR_MS;
}

function intactCatalogSha256(catalog) {
  if (!catalog || typeof catalog.fetchedAt !== "string" || !Array.isArray(catalog.models)) return null;
  const recomputed = catalogSha256({ fetchedAt: catalog.fetchedAt, models: catalog.models });
  return typeof catalog.sha256 === "string" && catalog.sha256 === recomputed ? recomputed : null;
}

async function resolveCatalog(deps, paths) {
  const injected = loadCatalog(deps, paths);
  if (injected) return injected;

  if (has(process.argv.slice(2), "offline") || deps.offline) {
    const latest = loadLatestCatalog(paths.profilesDir);
    if (!latest) throw new Error("offline requested but no cached catalog exists");
    if (latest.ageHours > 168) throw new Error(`offline catalog is ${Math.round(latest.ageHours)}h old (>7d); run without --offline`);
    return { ...latest.catalog, sha256: catalogSha256(latest.catalog) };
  }

  const latest = loadLatestCatalog(paths.profilesDir);
  if (latest?.catalog) {
    const intactSha = intactCatalogSha256(latest.catalog);
    const ageHours = cachedCatalogAgeHours(latest.catalog, deps.now);
    if (intactSha && ageHours <= CATALOG_MAX_AGE_HOURS) {
      return {
        fetchedAt: latest.catalog.fetchedAt,
        models: latest.catalog.models,
        sha256: intactSha,
      };
    }
  }

  const catalog = await fetchCatalogs({ fetchImpl: deps.fetchImpl, now: deps.now });
  saveCatalog(paths.profilesDir, catalog);
  return catalog;
}

function pendingPath(paths) {
  return join(paths.profilesDir, ".pending-plan.json");
}

async function cmdPlan(argv, deps) {
  const request = argv.find((arg, i) => i > 0 && !arg.startsWith("--") && !String(argv[i - 1]).startsWith("--"));
  if (!request) return { code: 2, stdout: "", stderr: `${USAGE}\nplan needs a request in quotes` };

  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };

  const paths = projectPaths(repoRoot);
  const globalFile = deps.globalFile ?? join(deps.homeDir ?? homedir(), ".config", "opencode", "opencode-model-router.overrides.jsonc");
  const sources = deps.presetsOverride
    ? { presets: deps.presetsOverride, fallbackPresets: {}, globalActivePreset: undefined }
    : readPresetSources(globalFile, paths.overrideFile);
  const state = deps.stateOverride ?? readGlobalState(deps.homeDir ?? homedir());
  const activePreset = deps.activePreset ?? state.activePreset ?? sources.globalActivePreset ?? "myopencode-mix";

  const offline = has(argv, "offline");
  const catalog = await resolveCatalog({ ...deps, offline: deps.offline || offline }, paths);
  let ranking;
  if (deps.rowsOverride !== undefined) {
    ranking = {
      rows: deps.rowsOverride,
      source: "override",
      sha256: createHash("sha256").update(JSON.stringify(deps.rowsOverride)).digest("hex"),
      freshness: "override",
      unranked: [],
      warnings: [],
    };
  } else {
    try {
      ranking = resolveRankingForPlan({
        profilesDir: paths.profilesDir,
        bundledFile: RANKING_FILE,
        offline: deps.offline || offline,
        now: deps.now ?? (() => new Date()),
      });
    } catch (error) {
      return { code: 3, stdout: "", stderr: error.message };
    }
  }
  const rows = ranking.rows;
  const requestedPct = request.match(/(\d+(?:\.\d+)?)\s*%/);
  const focusFromRequest = request.replace(/\s*\+?\d+(?:\.\d+)?\s*%/g, "").trim();
  const focus = flag(argv, "focus") ?? (focusFromRequest || request);
  const pct = flag(argv, "pct", requestedPct ? requestedPct[1] : "0");
  const tier = flag(argv, "tier", "medium");

  let plan;
  try {
    plan = buildPlan({
      request, focus, pct, tier, activePreset,
      presets: sources.presets, fallbackPresets: sources.fallbackPresets,
      models: catalog.models, rows,
      catalogFetchedAt: catalog.fetchedAt, catalogSha256: catalog.sha256,
      rankingSource: ranking.source,
      rankingSha256: ranking.sha256,
      rankingFreshness: ranking.freshness,
      unranked: ranking.unranked ?? [],
    });
  } catch (error) {
    return { code: 3, stdout: "", stderr: error.message };
  }
  plan = {
    ...plan,
    warnings: [...new Set([...(ranking.warnings ?? []), ...(plan.warnings ?? [])])],
  };

  if (plan.blocked) {
    const body = has(argv, "json")
      ? JSON.stringify(plan, null, 2)
      : renderBlocked(plan);
    return { code: 0, stdout: body, stderr: "" };
  }

  const full = { ...plan, hash: planHash({ ...plan, request: undefined }) };
  if (!deps.dryRun) {
    // plan persists the pending plan, never the override file.
    mkdirSync(paths.profilesDir, { recursive: true });
    writeFileSync(pendingPath(paths), JSON.stringify(full, null, 2), "utf8");
  }

  return { code: 0, stdout: has(argv, "json") ? JSON.stringify(full, null, 2) : renderHuman(full), stderr: "" };
}

function money(n) {
  return `$${Number(n).toFixed(3)}`;
}

function unrankedWarningText(plan) {
  return plan.unrankedModels?.length
    ? `${plan.unrankedModels.length} unranked model(s) excluded (rank -1): ${plan.unrankedModels.join(", ")}`
    : null;
}

function appendRankingNotes(lines, plan) {
  if (plan.unrankedModels?.length) {
    lines.push(`unranked (not scored, never selected): ${plan.unrankedModels.join(", ")}`);
  }
  const unrankedWarning = unrankedWarningText(plan);
  for (const warning of plan.warnings ?? []) {
    if (warning === unrankedWarning) continue;
    lines.push(`warning: ${warning}`);
  }
}

function renderBlocked(plan) {
  const lines = [
    `No genuine upgrade under the +${plan.pct}% ceiling for preset ${plan.preset}.`,
    `Baseline: ${plan.baseline.configId} at ${money(plan.baseline.blendUsd)}/1M blended.`,
    "Closest real upgrades:",
  ];
  for (const rung of plan.rungs) {
    lines.push(`  +${rung.deltaPct}%  ${rung.model.configId}  ${money(rung.model.blendUsd)}/1M`);
  }
  lines.push("Nothing was written.");
  appendRankingNotes(lines, plan);
  return lines.join("\n");
}

function renderHuman(plan) {
  const lines = [
    `preset:   ${plan.preset}`,
    `tier:     ${plan.tier}   ceiling +${plan.pct}%`,
    `baseline: ${plan.baseline.configId} @ ${money(plan.baseline.blendUsd)}/1M`,
    `winner:   ${plan.tierConfig.model} @ ${money(plan.winner.blendUsd)}/1M (${plan.winner.deltaPct >= 0 ? "+" : ""}${plan.winner.deltaPct}%)`,
    `costRatio: ${plan.tierConfig.costRatio}   go allowance: ${plan.winner.burnPct === null ? "n/a" : `${plan.winner.burnPct}% per 1M`}`,
    `activate: ${plan.activate}`,
    `return:   ${plan.reset}`,
    "",
    "After applying: /router-reload, then /preset " + plan.preset + ", then /router models.",
    `hash: ${plan.hash}`,
  ];
  appendRankingNotes(lines, plan);
  return lines.join("\n");
}

async function cmdApply(argv, deps) {
  const fromPlan = flag(argv, "from-plan");
  if (!fromPlan) return { code: 2, stdout: "", stderr: `${USAGE}\napply needs --from-plan <hash>` };

  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);

  const pending = pendingPath(paths);
  if (!existsSync(pending)) {
    return { code: 3, stdout: "", stderr: "stale plan: no pending plan; run plan first" };
  }

  const plan = JSON.parse(readFileSync(pending, "utf8"));
  const { hash, ...rest } = plan;
  const current = planHash({ ...rest, request: undefined });
  if (hash !== fromPlan || current !== hash) {
    return { code: 3, stdout: "", stderr: `stale plan: hash mismatch (have ${hash}, expected ${fromPlan})` };
  }

  if (!plan.rankingSha256 || !plan.rankingSource) {
    return { code: 3, stdout: "", stderr: "stale plan: missing ranking pin; run plan again" };
  }
  let currentRankingSha;
  try {
    if (plan.rankingSource === "override") {
      if (deps.rowsOverride === undefined) throw new Error("ranking override unavailable");
      currentRankingSha = createHash("sha256").update(JSON.stringify(deps.rowsOverride)).digest("hex");
    } else {
      currentRankingSha = createHash("sha256").update(readFileSync(plan.rankingSource)).digest("hex");
    }
  } catch {
    return { code: 3, stdout: "", stderr: "ranking changed since the plan was made; run plan again" };
  }
  if (currentRankingSha !== plan.rankingSha256) {
    return { code: 3, stdout: "", stderr: "ranking changed since the plan was made; run plan again" };
  }

  const latest = loadLatestCatalog(paths.profilesDir);
  const stored = latest?.catalog;
  const catalog = deps.catalogOverride
    ?? (stored
      ? {
        fetchedAt: stored.fetchedAt,
        models: stored.models,
        sha256: stored.sha256 ?? catalogSha256({ fetchedAt: stored.fetchedAt, models: stored.models }),
      }
      : null);
  if (!catalog || catalog.sha256 !== plan.catalogSha256) {
    return { code: 3, stdout: "", stderr: "stale plan: catalog changed since the plan was made; re-run plan" };
  }

  try {
    applyPlan({ paths, plan, catalog, stamp: stamp() });
  } catch (error) {
    return { code: 3, stdout: "", stderr: error.message };
  }

  try { unlinkSync(pending); } catch { /* already gone */ }
  return { code: 0, stdout: `applied ${plan.preset} to ${paths.overrideFile}\n${plan.activate}\n${plan.reset}`, stderr: "" };
}

async function cmdStatus(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  const globalFile = deps.globalFile ?? join(deps.homeDir ?? homedir(), ".config", "opencode", "opencode-model-router.overrides.jsonc");
  const sources = deps.presetsOverride
    ? { presets: deps.presetsOverride, fallbackPresets: {} }
    : readPresetSources(globalFile, paths.overrideFile);
  const state = deps.stateOverride ?? readGlobalState(deps.homeDir ?? homedir());
  const assessment = assessHazard({
    activePreset: state.activePreset,
    activeMode: state.activeMode,
    mergedPresetNames: Object.keys(sources.presets ?? {}),
    unreadable: state.error,
    resetName: deps.activePreset ?? sources.globalActivePreset ?? "myopencode-mix",
  });

  if (has(argv, "json")) {
    return { code: 0, stdout: JSON.stringify({ ...assessment, activePreset: state.activePreset, activeMode: state.activeMode }, null, 2), stderr: "" };
  }
  return { code: 0, stdout: `${assessment.level}: ${assessment.message}`, stderr: "" };
}

async function cmdList(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  if (!existsSync(paths.versionsDir)) return { code: 0, stdout: "no versions yet", stderr: "" };
  const names = readdirSync(paths.versionsDir).filter((n) => n.endsWith(".jsonc")).sort();
  return { code: 0, stdout: names.length ? names.join("\n") : "no versions yet", stderr: "" };
}

async function cmdRevert(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  const state = deps.stateOverride ?? readGlobalState(deps.homeDir ?? homedir());
  const wanted = argv[1] && !argv[1].startsWith("--") ? argv[1] : null;
  const reset = `/preset ${deps.activePreset ?? "myopencode-mix"}`;

  const filePresets = existsSync(paths.overrideFile)
    ? Object.keys(parseJsonc(readFileSync(paths.overrideFile, "utf8"))?.presets ?? {})
    : [];
  const removesActive = Boolean(state.activePreset)
    && filePresets.includes(state.activePreset)
    && (!wanted || state.activePreset === wanted);
  if (removesActive) {
    return { code: 3, stdout: "", stderr: `refusing to remove ${state.activePreset} while it is the active preset; run ${reset} first` };
  }

  // Keep the current file recoverable before replacing it.
  snapshot(paths.overrideFile, paths.versionsDir, stamp(), `pre-revert-${wanted ?? "baseline"}`);
  const baselineDir = join(paths.profilesDir, "baseline");

  if (wanted && existsSync(paths.versionsDir)) {
    const match = readdirSync(paths.versionsDir)
      .filter((n) => n.endsWith(`-${wanted}.jsonc`))
      .sort()
      .pop();
    if (match) {
      const { atomicWrite } = await import("./lib/profile-file.mjs");
      atomicWrite(paths.overrideFile, readFileSync(join(paths.versionsDir, match), "utf8"));
      return { code: 0, stdout: `restored ${wanted} from ${match}\n/router-reload\n${reset}`, stderr: "" };
    }
  }

  if (existsSync(paths.baselineFile)) {
    copyFileSync(paths.baselineFile, paths.overrideFile);
    return { code: 0, stdout: `reverted ${paths.overrideFile} to baseline\n/router-reload`, stderr: "" };
  }
  if (existsSync(join(baselineDir, "absent"))) {
    if (existsSync(paths.overrideFile)) unlinkSync(paths.overrideFile);
    return { code: 0, stdout: `removed ${paths.overrideFile} (it did not exist before this skill)\n/router-reload`, stderr: "" };
  }
  return { code: 3, stdout: "", stderr: "no baseline captured yet; nothing to revert to" };
}

async function cmdCatalog(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  let catalog;
  try {
    catalog = await resolveCatalog({ ...deps, offline: has(argv, "offline") }, paths);
  } catch (error) {
    return { code: 3, stdout: "", stderr: error.message };
  }
  const lines = catalog.models.map((m) => `${m.configId}\t${m.provider}\t${money(m.blendUsd)}\t${m.context}`);
  return { code: 0, stdout: lines.join("\n"), stderr: "" };
}

function fetchSourceError(error, extra = {}) {
  return {
    status: "error",
    fetchedAt: null,
    items: [],
    warnings: [],
    error: error instanceof Error ? error.message : String(error ?? "fetch failed"),
    ...extra,
  };
}

async function fetchSource(fetchFn, options, extra = {}) {
  try {
    return await fetchFn(options);
  } catch (error) {
    return fetchSourceError(error, extra);
  }
}

async function cmdRefresh(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  mkdirSync(paths.profilesDir, { recursive: true });
  const now = deps.now ?? (() => new Date());
  const offline = has(argv, "offline");
  const force = has(argv, "force");
  const env = deps.env ?? process.env;

  try {
    const { overlay, sha256: overlaySha256 } = loadOverlayWithSha256(paths.profilesDir);
    const bundledRows = parseRankingTable(readFileSync(RANKING_FILE, "utf8"));
    let catalog;
    let catalogPath = null;
    let lmarena;
    let livebench;
    let benchlm;
    let swebenchMultilingual;
    let previous = null;
    if (offline) {
      const latestCatalog = deps.catalogOverride ? null : loadLatestCatalog(paths.profilesDir);
      catalog = deps.catalogOverride ?? latestCatalog?.catalog;
      catalogPath = latestCatalog?.path ?? null;
      if (!catalog) {
        return { code: 3, stdout: "", stderr: "no cached catalog for offline refresh; run profile.mjs refresh online first" };
      }
      if (!catalog.sha256) catalog = { ...catalog, sha256: catalogSha256(catalog) };
      previous = loadLatestRanking(paths.profilesDir);
      const priorInputs = previous?.snapshot?.inputs ?? {};
      lmarena = deps.lmarenaOverride
        ?? (priorInputs.lmarena
          ? { ...priorInputs.lmarena, warnings: priorInputs.lmarena.warnings ?? [] }
          : { status: "skipped", configs: {}, warnings: [] });
      livebench = deps.livebenchOverride
        ?? priorInputs.livebench
        ?? { status: "skipped", fetchedAt: null, releaseDate: null, items: [], warnings: [] };
      benchlm = deps.benchlmOverride
        ?? priorInputs.benchlm
        ?? { status: "skipped", fetchedAt: null, items: [], warnings: [] };
      swebenchMultilingual = deps.swebenchMultilingualOverride
        ?? priorInputs.swebenchMultilingual
        ?? { status: "skipped", fetchedAt: null, items: [], warnings: [] };
    } else {
      if (!force) {
        const fresh = findFreshDailyRefresh(paths.profilesDir, { now });
        if (fresh) {
          const body = {
            skipped: true,
            fetchedAt: fresh.snapshot.fetchedAt,
            ageHours: Math.round(Math.max(0, fresh.ageHours) * 100) / 100,
            catalogPath: fresh.catalogPath,
            snapshotPath: fresh.snapshotPath,
            rankingSha256: fresh.rankingSha256,
          };
          if (has(argv, "json")) return { code: 0, stdout: JSON.stringify(body, null, 2), stderr: "" };
          return {
            code: 0,
            stdout: `refresh skipped: cached ranking is fresh (fetched ${body.fetchedAt}, ${body.ageHours}h old); use --force to refetch`,
            stderr: "",
          };
        }
      }
      if (deps.catalogOverride) {
        catalog = deps.catalogOverride;
      } else {
        catalog = await fetchCatalogs({ fetchImpl: deps.fetchImpl, now });
        catalogPath = saveCatalog(paths.profilesDir, catalog);
      }
      if (!catalog.sha256) catalog = { ...catalog, sha256: catalogSha256(catalog) };
      const lmarenaOptions = { fetchImpl: deps.fetchImpl, hfToken: env.HF_TOKEN };
      for (const key of ["sleepImpl", "pageDelayMs", "maxRetries", "retryBaseMs", "maxRetryDelayMs", "categories"]) {
        if (deps[key] !== undefined) lmarenaOptions[key] = deps[key];
      }
      const sourceOptions = { fetchImpl: deps.fetchImpl, now };
      lmarena = deps.lmarenaOverride ?? await fetchSource(fetchLmArena, lmarenaOptions, { configs: {} });
      livebench = deps.livebenchOverride ?? await fetchSource(fetchLivebench, sourceOptions, { releaseDate: null });
      benchlm = deps.benchlmOverride ?? await fetchSource(fetchBenchlm, sourceOptions);
      swebenchMultilingual = deps.swebenchMultilingualOverride ?? await fetchSource(fetchSwebenchMultilingual, sourceOptions);
    }

    const snapshot = scoreSnapshot({
      catalog,
      catalogPath,
      lmarena,
      livebench,
      benchlm,
      swebenchMultilingual,
      overlay,
      overlaySha256,
      bundledRows,
      now,
      offline,
      previousFetchedAt: previous?.snapshot?.fetchedAt ?? null,
    });
    const saved = saveRanking(paths.profilesDir, snapshot, { now });
    const countBasis = (basis) => snapshot.rows.filter((row) => row.basis === basis).length;
    const counts = {
      total: snapshot.rows.length + snapshot.unranked.length,
      blended: countBasis("blended"),
      lmarenaWebdev: countBasis("lmarena-webdev"),
      livebench: countBasis("livebench"),
      benchlm: countBasis("benchlm"),
      swebenchMultilingual: countBasis("swebench-multilingual"),
      overlay: countBasis("agent-overlay"),
      bundled: countBasis("bundled"),
      unranked: snapshot.unranked.length,
    };
    const body = {
      snapshotPath: saved.path,
      rankingSha256: saved.sha256,
      fetchedAt: snapshot.fetchedAt,
      measured: snapshot.measured,
      offline: snapshot.offline,
      counts,
      capabilities: capabilityCoverage(snapshot.capabilities),
      unranked: snapshot.unranked,
      warnings: snapshot.warnings,
      sources: snapshot.sources,
    };
    if (has(argv, "json")) return { code: 0, stdout: JSON.stringify(body, null, 2), stderr: "" };
    const lines = [
      `ranking snapshot: ${saved.path}`,
      `fetchedAt: ${snapshot.fetchedAt}   measured: ${snapshot.measured}   offline: ${snapshot.offline}`,
      `ranked: ${snapshot.rows.length} (blended ${counts.blended}, LMArena webdev ${counts.lmarenaWebdev}, LiveBench ${counts.livebench}, BenchLM ${counts.benchlm}, SWE-bench Multilingual ${counts.swebenchMultilingual}, overlay ${counts.overlay}, bundled ${counts.bundled})   unranked: ${counts.unranked}`,
    ];
    for (const warning of snapshot.warnings) lines.push(`warning: ${warning}`);
    if (snapshot.unranked.length) {
      lines.push(`unranked (not scored, never selected): ${snapshot.unranked.join(", ")}`);
    }
    return { code: 0, stdout: lines.join("\n"), stderr: "" };
  } catch (error) {
    return { code: 3, stdout: "", stderr: error.message };
  }
}

const CAPABILITY_TABLE_DIMENSIONS = ["frontend", "backend", "general", "reasoning", "multimodal", "agentic"];

const CAPABILITY_LABELS = {
  frontend: "FE",
  backend: "BE",
  general: "Gen",
  reasoning: "Reasoning",
  multimodal: "Multimodal",
  agentic: "Agentic",
};

function capabilityScaleRank(scale) {
  if (scale === "livebench-score") return 0;
  if (scale === "benchlm-score") return 1;
  if (scale === "swebench-resolve") return 2;
  if (scale === "lmarena-rating") return 3;
  return 4;
}

function formatCapabilities(entry) {
  const measured = CAPABILITY_TABLE_DIMENSIONS.filter((dim) => {
    const metric = entry?.scores?.[dim];
    return metric != null && typeof metric === "object";
  });
  if (measured.length === 0) return "-";
  return measured.map((dim) => CAPABILITY_LABELS[dim]).join(", ");
}

function snapshotRankById(snapshot) {
  const ranks = new Map();
  for (const row of Array.isArray(snapshot?.rows) ? snapshot.rows : []) {
    if (!row || typeof row.id !== "string") continue;
    if (Number.isFinite(row.rank) && row.rank >= 0 && row.rank <= 99) ranks.set(row.id, row.rank);
  }
  return ranks;
}

function compareCapabilityEntries(a, b, dimension) {
  const aMetric = a?.scores?.[dimension];
  const bMetric = b?.scores?.[dimension];
  const aMeasured = aMetric != null && typeof aMetric === "object";
  const bMeasured = bMetric != null && typeof bMetric === "object";
  if (aMeasured !== bMeasured) return aMeasured ? -1 : 1;
  if (aMeasured) {
    const aPercentile = Number.isFinite(aMetric.percentile) ? aMetric.percentile : Number.NEGATIVE_INFINITY;
    const bPercentile = Number.isFinite(bMetric.percentile) ? bMetric.percentile : Number.NEGATIVE_INFINITY;
    if (aPercentile !== bPercentile) return bPercentile - aPercentile;
    if (aMetric.scale === bMetric.scale) {
      const aValue = Number.isFinite(aMetric.value) ? aMetric.value : Number.NEGATIVE_INFINITY;
      const bValue = Number.isFinite(bMetric.value) ? bMetric.value : Number.NEGATIVE_INFINITY;
      if (aValue !== bValue) return bValue - aValue;
    }
    const aScale = capabilityScaleRank(aMetric.scale);
    const bScale = capabilityScaleRank(bMetric.scale);
    if (aScale !== bScale) return aScale - bScale;
  }
  return String(a?.id ?? "").localeCompare(String(b?.id ?? ""));
}

async function cmdCapabilities(argv, deps) {
  const repoRoot = deps.repoRoot ?? findRepoRoot(deps.cwd ?? process.cwd(), { homeDir: deps.homeDir ?? homedir() });
  if (!repoRoot) return { code: 2, stdout: "", stderr: "not inside a repository (no .git found)" };
  const paths = projectPaths(repoRoot);
  const sort = flag(argv, "sort", "rank");
  if (sort !== "rank" && !CAPABILITY_DIMENSIONS.includes(sort)) {
    return {
      code: 2,
      stdout: "",
      stderr: `${USAGE}\nunknown sort dimension: ${sort} (use rank|${CAPABILITY_DIMENSIONS.join("|")})`,
    };
  }

  let loaded;
  try {
    loaded = loadLatestRanking(paths.profilesDir);
  } catch (error) {
    return { code: 3, stdout: "", stderr: error.message };
  }
  if (!loaded) {
    return { code: 3, stdout: "", stderr: "no ranking snapshot: run profile.mjs refresh first" };
  }
  const snapshot = loaded.snapshot;
  const currentDate = nowDate(deps.now ?? (() => new Date()));
  const ageHours = (currentDate.getTime() - Date.parse(snapshot.fetchedAt)) / HOUR_MS;
  if (!Number.isFinite(ageHours) || ageHours > 24) {
    return { code: 3, stdout: "", stderr: "ranking is stale: run profile.mjs refresh first" };
  }
  if (!snapshot.capabilities || typeof snapshot.capabilities !== "object" || Array.isArray(snapshot.capabilities)) {
    return { code: 3, stdout: "", stderr: "ranking snapshot has no capability profile: run profile.mjs refresh first" };
  }

  const rankById = snapshotRankById(snapshot);
  const entries = Object.values(snapshot.capabilities)
    .filter((entry) => entry?.provider === "opencode-go")
    .map((entry) => {
      const rank = rankById.get(entry?.id);
      return { ...entry, rank: Number.isFinite(rank) ? rank : null };
    });
  entries.sort((a, b) => {
    if (sort === "rank") {
      const aRank = Number.isFinite(a.rank) ? a.rank : null;
      const bRank = Number.isFinite(b.rank) ? b.rank : null;
      if (aRank !== null && bRank === null) return -1;
      if (aRank === null && bRank !== null) return 1;
      if (aRank !== null && bRank !== null && aRank !== bRank) return bRank - aRank;
      return compareCapabilityEntries(a, b, "general");
    }
    return compareCapabilityEntries(a, b, sort);
  });

  if (has(argv, "json")) {
    const ordered = {};
    for (const entry of entries) ordered[entry.id] = entry;
    return {
      code: 0,
      stdout: JSON.stringify({
        snapshotPath: loaded.path,
        fetchedAt: snapshot.fetchedAt,
        rankingSha256: loaded.sha256,
        capabilities: ordered,
      }, null, 2),
      stderr: "",
    };
  }

  const header = ["rank", "model id", "capabilities", "context", "go limit"];
  const rows = entries.map((entry) => [
    Number.isFinite(entry.rank) ? String(entry.rank) : "-",
    String(entry.id ?? ""),
    formatCapabilities(entry),
    entry.facts?.context != null ? String(entry.facts.context) : "-",
    formatGoLimit(String(entry.id ?? "")),
  ]);
  const widths = header.map((title, index) => Math.max(title.length, ...rows.map((row) => row[index].length)));
  const formatRow = (row) => row.map((cell, index) => cell.padEnd(widths[index])).join("  ").trimEnd();
  const lines = [
    formatRow(header),
    widths.map((width) => "-".repeat(width)).join("  "),
    ...rows.map(formatRow),
  ];
  return { code: 0, stdout: lines.join("\n"), stderr: "" };
}

export async function dispatch(argv, deps = {}) {
  const [command, ...rest] = argv;
  switch (command) {
    case "refresh": return cmdRefresh(["refresh", ...rest], deps);
    case "plan": return cmdPlan(["plan", ...rest], deps);
    case "apply": return cmdApply(["apply", ...rest], deps);
    case "status": return cmdStatus(["status", ...rest], deps);
    case "list": return cmdList(["list", ...rest], deps);
    case "revert": return cmdRevert(["revert", ...rest], deps);
    case "catalog": return cmdCatalog(["catalog", ...rest], deps);
    case "capabilities": return cmdCapabilities(["capabilities", ...rest], deps);
    default:
      return { code: 2, stdout: "", stderr: USAGE };
  }
}

const invokedDirectly = process.argv[1] && process.argv[1].endsWith("profile.mjs");
if (invokedDirectly) {
  const out = await dispatch(process.argv.slice(2));
  if (out.stdout) process.stdout.write(`${out.stdout}\n`);
  if (out.stderr) process.stderr.write(`${out.stderr}\n`);
  process.exitCode = out.code;
}


