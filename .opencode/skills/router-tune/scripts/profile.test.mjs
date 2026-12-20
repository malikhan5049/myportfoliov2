import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFileSync, mkdtempSync, mkdirSync, writeFileSync, existsSync, unlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { dispatch } from "./profile.mjs";
import { saveRanking } from "./lib/ranking-store.mjs";
import { normalizeItems } from "./lib/catalog.mjs";

const payload = JSON.parse(readFileSync(new URL("../fixtures/catalog-sample.json", import.meta.url)));
const catalog = { models: normalizeItems("opencode-go", payload), fetchedAt: "2026-12-13T10:00:00.000Z", sha256: "fixture" };
const rows = [
  { id: "deepseek-v4.1-flash", rank: 50, focusWeights: {} },
  { id: "glm-5.3", rank: 80, focusWeights: {} },
];
const presets = {
  "myopencode-mix": {
    fast: { model: "opencode/hy4-flash-free", costRatio: 1, steps: 30 },
    medium: { model: "opencode-go/deepseek-v4.1-flash", costRatio: 2, steps: 60 },
    heavy: { model: "opencode-go/glm-5.3", costRatio: 8, steps: 120 },
  },
};
const fixtureDeps = { cwd: process.cwd(), dryRun: true, catalogOverride: catalog, rowsOverride: rows, presetsOverride: presets };

test("plan without a request exits 2 with usage", async () => {
  const out = await dispatch(["plan"], fixtureDeps);
  assert.equal(out.code, 2);
  assert.match(out.stderr, /usage/i);
});

test("plan --json emits a plan object with a hash", async () => {
  const out = await dispatch(["plan", "ui worth it", "--tier", "medium", "--pct", "300", "--json"], fixtureDeps);
  assert.equal(out.code, 0);
  const plan = JSON.parse(out.stdout);
  assert.equal(typeof plan.preset, "string");
  assert.equal(plan.hash.length, 12);
});

test("plan reports rungs instead of a placebo when the budget buys nothing", async () => {
  const out = await dispatch(["plan", "ui worth it", "--tier", "medium", "--pct", "30", "--json"], fixtureDeps);
  assert.equal(out.code, 0);
  const plan = JSON.parse(out.stdout);
  assert.equal(plan.blocked, "no-upgrade-in-budget");
  assert.equal(plan.rungs.length, 1);
});

test("apply without --from-plan refuses", async () => {
  const out = await dispatch(["apply"], fixtureDeps);
  assert.equal(out.code, 2);
  assert.match(out.stderr, /from-plan/i);
});

test("apply with a mismatched hash refuses", async () => {
  const out = await dispatch(["apply", "--from-plan", "deadbeef1234"], fixtureDeps);
  assert.notEqual(out.code, 0);
  assert.match(out.stderr, /stale|mismatch|pending/i);
});

test("status reports the hazard for a foreign active preset", async () => {
  const out = await dispatch(["status", "--json"], {
    ...fixtureDeps,
    stateOverride: { activePreset: "mix-elsewhere-q10" },
  });
  assert.match(out.stdout, /hazard/i);
});

test("unknown subcommand exits 2", async () => {
  const out = await dispatch(["frobnicate"], fixtureDeps);
  assert.equal(out.code, 2);
});

test("parses the percentage from the request when --pct is absent", async () => {
  const out = await dispatch(["plan", "ui worth +30%", "--tier", "medium", "--json"], fixtureDeps);
  assert.equal(out.code, 0);
  assert.equal(JSON.parse(out.stdout).pct, 30);
});

test("revert refuses while one of this repo's presets is active", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-rev-"));
  mkdirSync(join(repo, ".opencode", "router-profiles", "baseline"), { recursive: true });
  writeFileSync(join(repo, ".opencode", "opencode-model-router.overrides.jsonc"),
    '{\r\n  "presets": { "mix-x-q10": { "fast": { "model": "a" } } }\r\n}\r\n');
  writeFileSync(join(repo, ".opencode", "router-profiles", "baseline", "absent"), "absent\n");
  const out = await dispatch(["revert"], { ...fixtureDeps, repoRoot: repo, stateOverride: { activePreset: "mix-x-q10" } });
  assert.equal(out.code, 3);
  assert.match(out.stderr, /\/preset/);
});

test("revert removes the override file when none existed before", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-rev2-"));
  mkdirSync(join(repo, ".opencode", "router-profiles", "baseline"), { recursive: true });
  writeFileSync(join(repo, ".opencode", "opencode-model-router.overrides.jsonc"), "{\r\n}\r\n");
  writeFileSync(join(repo, ".opencode", "router-profiles", "baseline", "absent"), "absent\n");
  const out = await dispatch(["revert"], { ...fixtureDeps, repoRoot: repo, stateOverride: {} });
  assert.equal(out.code, 0);
  assert.equal(existsSync(join(repo, ".opencode", "opencode-model-router.overrides.jsonc")), false);
});

function refreshFetch({
  known = ["known", "mystery"],
  livebenchCsv = "model,long_agentic,reasoning,coding,design\nknown,70,80,90,60\n",
  benchlmModels = [{ model: "known", categoryScores: { coding: 85, agentic: 75, reasoning: 80 } }],
  benchlmMarkdown = "",
  swebenchHtml = '<table><tr><td><a href="/models/known">known</a></td><td><button>72.5</button></td></tr></table>',
  lmarenaRows = [{
    model_name: "known", organization: "acme", rating: 1500, rank: 1,
    category: "overall", leaderboard_publish_date: "2026-11-22",
  }],
} = {}) {
  return async (url) => {
    if (url.includes("opencode.ai/inference")) {
      return {
        ok: true,
        json: async () => ({
          object: "list",
          data: known.map((id) => ({
            id, object: "model", owned_by: "opencode", name: id, type: "chat",
            limit: { context: 128000, output: 16000 },
            capabilities: { tools: { supported: true } },
            modalities: { input: ["text"], output: ["text"] },
            release_date: "2026-12-01",
            cost: { text: { input: { price: 0.1 }, output: { price: 0.4 } } },
            go: { monthly_usage: { go: 10 }, training: false, zdr: true },
          })),
        }),
      };
    }
    if (url === "https://livebench.ai/") {
      return { ok: true, status: 200, text: async () => '<script src="/static/js/main.js"></script>' };
    }
    if (url.includes("livebench.ai/static/js/main")) {
      return { ok: true, status: 200, text: async () => 'const releaseDates = ["20261201"];' };
    }
    if (url.includes("livebench.ai/data/")) {
      return { ok: true, status: 200, text: async () => livebenchCsv };
    }
    if (url === "https://benchlm.ai/api/data/leaderboard") {
      return { ok: true, status: 200, json: async () => ({ models: benchlmModels }) };
    }
    if (url === "https://benchlm.ai/md/coding.md") {
      return { ok: true, status: 200, text: async () => benchlmMarkdown };
    }
    if (url === "https://llm-stats.com/benchmarks/swe-bench-multilingual") {
      return { ok: true, status: 200, text: async () => swebenchHtml };
    }
    if (url.includes("datasets-server.huggingface.co")) {
      return {
        ok: true,
        json: async () => ({
          num_rows_total: lmarenaRows.length,
          rows: lmarenaRows.map((row) => ({ row })),
        }),
      };
    }
    throw new Error(`unexpected fetch: ${url}`);
  };
}

function refreshDeps(repo, fetchImpl = refreshFetch()) {
  return {
    repoRoot: repo,
    fetchImpl,
    env: { HF_TOKEN: "hf-test" },
    now: () => new Date("2026-12-15T10:00:00Z"),
    pageDelayMs: 0,
    sleepImpl: async () => {},
  };
}

test("refresh fetches catalog and sources, writes a snapshot and reports unranked", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const out = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.measured, true);
  assert.ok(body.snapshotPath.endsWith(".json"));
  assert.deepEqual(body.unranked, ["mystery"]);
  assert.equal(body.counts.total, 2);
  const snap = JSON.parse(readFileSync(body.snapshotPath, "utf8"));
  assert.equal(snap.rows[0].rank, 99);
  assert.equal(snap.rows[0].basis, "blended");
  assert.ok(snap.catalogPath.endsWith(".json"));
  assert.equal(body.counts.blended, 1);
  assert.equal(body.counts.unranked, 1);
  const lmarenaSource = snap.sources.find((s) => s.name === "lmarena");
  assert.equal(lmarenaSource.configs.webdev.status, "ok");
  assert.equal(lmarenaSource.configs.webdev.publishDate, "2026-11-22");
  const livebenchSource = snap.sources.find((s) => s.name === "livebench");
  assert.equal(livebenchSource.items, 1);
  assert.equal(livebenchSource.releaseDate, "20261201");
  assert.equal(livebenchSource.fetchedAt, "2026-12-15T10:00:00.000Z");
  const benchlmSource = snap.sources.find((s) => s.name === "benchlm");
  assert.equal(benchlmSource.items, 1);
  assert.equal(benchlmSource.attribution, "Data from BenchLM.ai");
  assert.equal(benchlmSource.fetchedAt, "2026-12-15T10:00:00.000Z");
  const sweSource = snap.sources.find((s) => s.name === "swebench-multilingual");
  assert.equal(sweSource.items, 1);
  assert.equal(sweSource.fetchedAt, "2026-12-15T10:00:00.000Z");
});

test("refresh --offline makes no network call and preserves fetchedAt and offline flag", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-off-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const online = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(online.code, 0);
  const offlineOut = await dispatch(
    ["refresh", "--offline", "--json"],
    {
      ...refreshDeps(repo, async () => { throw new Error("no network"); }),
      now: () => new Date("2026-12-15T12:00:00Z"),
    },
  );
  assert.equal(offlineOut.code, 0);
  const body = JSON.parse(offlineOut.stdout);
  assert.equal(body.offline, true);
  assert.equal(body.fetchedAt, "2026-12-15T10:00:00.000Z");
});

test("refresh --offline without cached catalog fails clearly", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-empty-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const out = await dispatch(["refresh", "--offline", "--json"], refreshDeps(repo));
  assert.equal(out.code, 3);
  assert.match(out.stderr, /no cached catalog/);
});

test("refresh skips network when the latest measured online snapshot is under 24h old", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-skip-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const first = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(first.code, 0);
  const firstBody = JSON.parse(first.stdout);
  const out = await dispatch(
    ["refresh", "--json"],
    {
      ...refreshDeps(repo, async () => { throw new Error("network should not be called"); }),
      now: () => new Date("2026-12-15T12:00:00Z"),
    },
  );
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.skipped, true);
  assert.equal(body.fetchedAt, firstBody.fetchedAt);
  assert.ok(body.catalogPath.endsWith(".json"));
  assert.equal(body.snapshotPath, firstBody.snapshotPath);
  assert.equal(body.rankingSha256, firstBody.rankingSha256);
});

test("refresh skip clamps slightly-future ageHours to zero in JSON and human output", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-skew-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  assert.equal((await dispatch(["refresh", "--json"], refreshDeps(repo))).code, 0);
  const skewed = {
    ...refreshDeps(repo, async () => { throw new Error("network should not be called"); }),
    now: () => new Date("2026-12-15T09:30:00Z"),
  };
  const jsonOut = await dispatch(["refresh", "--json"], skewed);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const body = JSON.parse(jsonOut.stdout);
  assert.equal(body.skipped, true);
  assert.equal(body.ageHours, 0);
  assert.ok(body.ageHours >= 0);

  const humanOut = await dispatch(["refresh"], skewed);
  assert.equal(humanOut.code, 0, humanOut.stderr);
  assert.match(humanOut.stdout, /skip/i);
  assert.doesNotMatch(humanOut.stdout, /-\d+(\.\d+)?h old/);
  assert.match(humanOut.stdout, /0h old/);
});

test("refresh hits the network again once the snapshot is 25h old", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-stale-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const first = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(first.code, 0);
  const firstBody = JSON.parse(first.stdout);
  const deps = refreshDeps(repo);
  deps.now = () => new Date("2026-12-16T11:00:00Z");
  const out = await dispatch(["refresh", "--json"], deps);
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  assert.equal(body.fetchedAt, "2026-12-16T11:00:00.000Z");
  assert.notEqual(body.snapshotPath, firstBody.snapshotPath);
});

test("refresh --force fetches even when the cached snapshot is fresh", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-force-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  assert.equal((await dispatch(["refresh", "--json"], refreshDeps(repo))).code, 0);
  let calls = 0;
  const base = refreshFetch();
  const counting = async (url) => {
    calls += 1;
    return base(url);
  };
  const out = await dispatch(
    ["refresh", "--force", "--json"],
    { ...refreshDeps(repo, counting), now: () => new Date("2026-12-15T11:00:00Z") },
  );
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  assert.ok(calls > 0);
  assert.equal(body.fetchedAt, "2026-12-15T11:00:00.000Z");
});

test("an offline snapshot does not satisfy the daily online skip", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-offline-skip-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  assert.equal((await dispatch(["refresh", "--json"], refreshDeps(repo))).code, 0);
  const offline = await dispatch(["refresh", "--offline", "--json"], refreshDeps(repo));
  assert.equal(offline.code, 0);
  assert.equal(JSON.parse(offline.stdout).offline, true);
  let calls = 0;
  const base = refreshFetch();
  const counting = async (url) => {
    calls += 1;
    return base(url);
  };
  const out = await dispatch(["refresh", "--json"], refreshDeps(repo, counting));
  assert.equal(out.code, 0);
  assert.ok(calls > 0);
  assert.notEqual(JSON.parse(out.stdout).skipped, true);
});

test("human refresh output explains the fresh skip and --force", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-human-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  assert.equal((await dispatch(["refresh", "--json"], refreshDeps(repo))).code, 0);
  const out = await dispatch(
    ["refresh"],
    {
      ...refreshDeps(repo, async () => { throw new Error("network should not be called"); }),
      now: () => new Date("2026-12-15T11:00:00Z"),
    },
  );
  assert.equal(out.code, 0);
  assert.match(out.stdout, /skip/i);
  assert.match(out.stdout, /fresh/i);
  assert.match(out.stdout, /--force/);
});

test("refresh reports an invalid ranking overlay as a clean error", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-bad-overlay-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  mkdirSync(join(repo, ".opencode", "router-profiles"), { recursive: true });
  writeFileSync(join(repo, ".opencode", "router-profiles", "ranking-overlay.json"), "{not json", "utf8");
  const out = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(out.code, 3);
  assert.match(out.stderr, /invalid ranking overlay/);
});

function planRefreshFetch() {
  return refreshFetch({
    known: ["base-model", "better-model", "mystery"],
    livebenchCsv: "model,long_agentic,reasoning,coding,design\nbase-model,40,45,50,45\nbetter-model,75,80,85,80\n",
    benchlmModels: [
      { model: "base-model", categoryScores: { coding: 50, agentic: 45, reasoning: 45 } },
      { model: "better-model", categoryScores: { coding: 80, agentic: 75, reasoning: 80 } },
    ],
    swebenchHtml: '<table><tr><td><a href="/models/base-model">base-model</a></td><td><button>55</button></td></tr><tr><td><a href="/models/better-model">better-model</a></td><td><button>80</button></td></tr></table>',
    lmarenaRows: [],
  });
}

function planRepoDeps(repo, fetchImpl = planRefreshFetch()) {
  return {
    repoRoot: repo,
    fetchImpl,
    env: { HF_TOKEN: "hf-test" },
    now: () => new Date("2026-12-15T10:00:00Z"),
    pageDelayMs: 0,
    sleepImpl: async () => {},
    stateOverride: {},
    presetsOverride: {
      "myopencode-mix": {
        fast: { model: "opencode-go/base-model", costRatio: 1, steps: 30 },
        medium: { model: "opencode-go/base-model", costRatio: 2, steps: 60 },
        heavy: { model: "opencode-go/better-model", costRatio: 4, steps: 120 },
      },
    },
  };
}

test("plan refuses a missing or stale local ranking with a refresh instruction", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-plan-fresh-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const deps = planRepoDeps(repo);
  const out = await dispatch(["plan", "cheaper", "--json"], { ...deps, catalogOverride: catalog });
  assert.equal(out.code, 3);
  assert.match(out.stderr, /refresh/);
});

test("plan proceeds with unranked models, reports them, pins ranking sha, apply verifies it", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-plan-pin-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const deps = planRepoDeps(repo);
  await dispatch(["refresh", "--json"], deps);
  const planOut = await dispatch(["plan", "cheaper", "--json"], deps);
  assert.equal(planOut.code, 0);
  const plan = JSON.parse(planOut.stdout);
  assert.match(plan.rankingSha256, /^[0-9a-f]{12,64}$/);
  assert.ok(plan.warnings.some((w) => w.includes("mystery")));
  const applyOut = await dispatch(["apply", "--from-plan", plan.hash], deps);
  assert.equal(applyOut.code, 0);

  const plan2 = JSON.parse((await dispatch(["plan", "cheaper", "--json"], deps)).stdout);
  writeFileSync(plan2.rankingSource, readFileSync(plan2.rankingSource, "utf8") + "\n");
  const bad = await dispatch(["apply", "--from-plan", plan2.hash], deps);
  assert.equal(bad.code, 3);
  assert.match(bad.stderr, /ranking changed/);
});

test("plan human output lists unranked models once", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-plan-human-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const deps = planRepoDeps(repo);
  await dispatch(["refresh", "--json"], deps);
  const out = await dispatch(["plan", "cheaper"], deps);
  assert.equal(out.code, 0);
  assert.equal((out.stdout.match(/mystery/g) ?? []).length, 1);
});

test("plan after an online refresh reuses the cached catalog and a following refresh still skips with no network", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-plan-reuse-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const base = planRepoDeps(repo);
  const first = await dispatch(["refresh", "--json"], base);
  assert.equal(first.code, 0);
  let calls = 0;
  const forbidden = async (url) => {
    calls += 1;
    throw new Error(`network should not be called: ${url}`);
  };
  const later = () => new Date("2026-12-15T10:30:00Z");

  const planOut = await dispatch(["plan", "cheaper", "--json"], { ...base, fetchImpl: forbidden, now: later });
  assert.equal(planOut.code, 0, planOut.stderr);
  assert.equal(calls, 0);

  const refreshOut = await dispatch(["refresh", "--json"], { ...base, fetchImpl: forbidden, now: later });
  assert.equal(refreshOut.code, 0, refreshOut.stderr);
  assert.equal(JSON.parse(refreshOut.stdout).skipped, true);
  assert.equal(calls, 0);
});

test("catalog reuses a fresh cached catalog and refetches once it is older than 24h", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-catalog-age-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  assert.equal((await dispatch(["refresh", "--json"], refreshDeps(repo))).code, 0);
  let calls = 0;
  const baseFetch = refreshFetch();
  const counting = async (url) => {
    calls += 1;
    return baseFetch(url);
  };

  const fresh = await dispatch(["catalog"], {
    repoRoot: repo,
    fetchImpl: counting,
    now: () => new Date("2026-12-15T11:00:00Z"),
  });
  assert.equal(fresh.code, 0);
  assert.equal(calls, 0);

  const stale = await dispatch(["catalog"], {
    repoRoot: repo,
    fetchImpl: counting,
    now: () => new Date("2026-12-16T10:01:00Z"),
  });
  assert.equal(stale.code, 0);
  assert.ok(calls > 0);
});

const overlayDir = (repo) => join(repo, ".opencode", "router-profiles");
const overlayFileOf = (repo) => join(overlayDir(repo), "ranking-overlay.json");
const fileSha256 = (path) => createHash("sha256").update(readFileSync(path, "utf8")).digest("hex");

test("refresh skips when the ranking overlay is unchanged", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-overlay-same-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: "mystery", rank: 70, ui: 1, general: 0, backend: 1, notes: "judged" }] }, null, 2));

  const first = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const snapshot = JSON.parse(readFileSync(JSON.parse(first.stdout).snapshotPath, "utf8"));
  assert.equal(snapshot.overlaySha256, fileSha256(overlayFile));

  const out = await dispatch(["refresh", "--json"], {
    ...refreshDeps(repo, async () => { throw new Error("network should not be called"); }),
    now: () => new Date("2026-12-15T10:30:00Z"),
  });
  assert.equal(out.code, 0, out.stderr);
  assert.equal(JSON.parse(out.stdout).skipped, true);
});

test("overlay added after the snapshot does not invalidate the once-daily skip until forced", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-overlay-add-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const first = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const firstBody = JSON.parse(first.stdout);
  const firstSnap = JSON.parse(readFileSync(firstBody.snapshotPath, "utf8"));
  assert.equal(firstSnap.overlaySha256, null);

  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: "mystery", rank: 70, ui: 1, general: 0, backend: 1, notes: "judged" }] }, null, 2));

  let calls = 0;
  const baseFetch = refreshFetch();
  const counting = async (url) => {
    calls += 1;
    return baseFetch(url);
  };
  const skipped = await dispatch(["refresh", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:30:00Z"),
  });
  assert.equal(skipped.code, 0, skipped.stderr);
  assert.equal(calls, 0);
  const skippedBody = JSON.parse(skipped.stdout);
  assert.equal(skippedBody.skipped, true);
  assert.equal(skippedBody.snapshotPath, firstBody.snapshotPath);
  assert.equal(skippedBody.rankingSha256, firstBody.rankingSha256);

  const out = await dispatch(["refresh", "--force", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:30:00Z"),
  });
  assert.equal(out.code, 0, out.stderr);
  assert.ok(calls > 0);
  const body = JSON.parse(out.stdout);
  assert.notEqual(body.skipped, true);
  const snapshot = JSON.parse(readFileSync(body.snapshotPath, "utf8"));
  assert.equal(snapshot.overlaySha256, fileSha256(overlayFile));
  const mystery = snapshot.rows.find((row) => row.id === "mystery");
  assert.ok(mystery);
  assert.equal(mystery.basis, "agent-overlay");
  assert.equal(mystery.rank, 70);
  assert.equal(snapshot.sources.find((s) => s.name === "agent-overlay").status, "ok");
});

test("overlay changes and removal keep the once-daily skip until forced", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-overlay-change-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  mkdirSync(overlayDir(repo), { recursive: true });
  const overlayFile = overlayFileOf(repo);
  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: "mystery", rank: 70, ui: 1, general: 0, backend: 1 }] }, null, 2));
  const first = await dispatch(["refresh", "--json"], refreshDeps(repo));
  assert.equal(first.code, 0, first.stderr);
  const firstBody = JSON.parse(first.stdout);
  const firstSnap = JSON.parse(readFileSync(firstBody.snapshotPath, "utf8"));

  writeFileSync(overlayFile, JSON.stringify({ rows: [{ id: "mystery", rank: 66, ui: 1, general: 0, backend: 1 }] }, null, 2));
  const baseFetch = refreshFetch();
  let calls = 0;
  const counting = async (url) => {
    calls += 1;
    return baseFetch(url);
  };
  const skipped = await dispatch(["refresh", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:15:00Z"),
  });
  assert.equal(skipped.code, 0, skipped.stderr);
  assert.equal(calls, 0);
  const skippedBody = JSON.parse(skipped.stdout);
  assert.equal(skippedBody.skipped, true);
  assert.equal(skippedBody.rankingSha256, firstBody.rankingSha256);

  const changed = await dispatch(["refresh", "--force", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:15:00Z"),
  });
  assert.equal(changed.code, 0, changed.stderr);
  assert.ok(calls > 0);
  const changedBody = JSON.parse(changed.stdout);
  assert.notEqual(changedBody.skipped, true);
  const changedSnap = JSON.parse(readFileSync(changedBody.snapshotPath, "utf8"));
  assert.notEqual(changedSnap.overlaySha256, firstSnap.overlaySha256);
  assert.equal(changedSnap.overlaySha256, fileSha256(overlayFile));
  assert.equal(changedSnap.rows.find((row) => row.id === "mystery").rank, 66);

  const callsBeforeRemoval = calls;
  unlinkSync(overlayFile);
  const skippedRemoval = await dispatch(["refresh", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:30:00Z"),
  });
  assert.equal(skippedRemoval.code, 0, skippedRemoval.stderr);
  assert.equal(calls, callsBeforeRemoval);
  assert.equal(JSON.parse(skippedRemoval.stdout).skipped, true);

  const removed = await dispatch(["refresh", "--force", "--json"], {
    ...refreshDeps(repo, counting),
    now: () => new Date("2026-12-15T10:30:00Z"),
  });
  assert.equal(removed.code, 0, removed.stderr);
  assert.ok(calls > callsBeforeRemoval);
  const removedBody = JSON.parse(removed.stdout);
  assert.notEqual(removedBody.skipped, true);
  const removedSnap = JSON.parse(readFileSync(removedBody.snapshotPath, "utf8"));
  assert.equal(removedSnap.overlaySha256, null);
  assert.deepEqual(removedSnap.unranked, ["mystery"]);
  assert.equal(removedSnap.sources.find((s) => s.name === "agent-overlay").status, "skipped");
});

test("refresh with all measured sources failing marks the snapshot unmeasured and online plan refuses it", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-refresh-unmeasured-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const base = planRefreshFetch();
  const fetchImpl = async (url) => {
    if (
      url.includes("livebench.ai")
      || url.includes("benchlm.ai")
      || url.includes("llm-stats.com")
      || url.includes("datasets-server.huggingface.co")
    ) {
      return { ok: false, status: 503 };
    }
    return base(url);
  };
  const deps = planRepoDeps(repo, fetchImpl);
  const out = await dispatch(["refresh", "--json"], deps);
  assert.equal(out.code, 0);
  const body = JSON.parse(out.stdout);
  assert.equal(body.measured, false);
  const snap = JSON.parse(readFileSync(body.snapshotPath, "utf8"));
  assert.equal(snap.measured, false);
  assert.ok(snap.warnings.length > 0);
  const planOut = await dispatch(["plan", "cheaper", "--json"], deps);
  assert.equal(planOut.code, 3);
  assert.match(planOut.stderr, /refresh/);
});

test("capabilities --json and --sort expose profiles for ranked and unranked models", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-capabilities-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const deps = refreshDeps(repo);
  const refresh = await dispatch(["refresh", "--json"], deps);
  assert.equal(refresh.code, 0, refresh.stderr);
  const out = await dispatch(["capabilities", "--json", "--sort", "frontend"], deps);
  assert.equal(out.code, 0, out.stderr);
  const body = JSON.parse(out.stdout);
  assert.ok(body.snapshotPath.endsWith(".json"));
  assert.equal(body.fetchedAt, "2026-12-15T10:00:00.000Z");
  assert.match(body.rankingSha256, /^[0-9a-f]{12,64}$/);
  assert.equal(body.capabilities.known.scores.general.value, 75);
  assert.equal(body.capabilities.known.scores.general.scale, "livebench-score");
  assert.equal(body.capabilities.known.scores.general.source, "livebench");
  assert.equal(body.capabilities.known.scores.general.metric, "composite");
  assert.equal(body.capabilities.known.scores.general.percentile, 100);
  assert.equal(body.capabilities.known.scores.reasoning.value, 80);
  assert.equal(body.capabilities.known.scores.reasoning.scale, "livebench-score");
  assert.equal(body.capabilities.known.scores.reasoning.metric, "reasoning");
  assert.equal(body.capabilities.known.scores.backend.value, 72.5);
  assert.equal(body.capabilities.known.scores.backend.scale, "swebench-resolve");
  assert.equal(body.capabilities.known.scores.backend.source, "swebench-multilingual");
  assert.equal(body.capabilities.known.scores.backend.metric, "resolve");
  assert.equal(body.capabilities.known.scores.frontend.value, 1500);
  assert.equal(body.capabilities.known.scores.frontend.scale, "lmarena-rating");
  assert.equal(body.capabilities.known.scores.frontend.source, "lmarena");
  assert.equal(body.capabilities.known.scores.frontend.metric, "webdev.overall");
  assert.equal(body.capabilities.known.scores.frontend.percentile, 100);
  assert.equal(body.capabilities.known.scores.agentic.value, 70);
  assert.equal(body.capabilities.known.scores.agentic.scale, "livebench-score");
  assert.equal(body.capabilities.known.scores.agentic.metric, "long_agentic");
  assert.equal(body.capabilities.known.scores.multimodal, null);
  assert.equal(body.capabilities.mystery.scores.general, null);
  assert.equal(body.capabilities.known.rank, 99);
  assert.equal(body.capabilities.mystery.rank, null);
  assert.deepEqual(Object.keys(body.capabilities), ["known", "mystery"]);

  const human = await dispatch(["capabilities", "--sort", "frontend"], deps);
  assert.equal(human.code, 0, human.stderr);
  const lines = human.stdout.trim().split("\n");
  assert.match(lines[0], /rank\s+model id\s+capabilities\s+context\s+go limit$/);
  assert.doesNotMatch(lines[0], /blend/);
  const knownIndex = lines.findIndex((line) => /\bknown\b/.test(line));
  const mysteryIndex = lines.findIndex((line) => /\bmystery\b/.test(line));
  assert.ok(knownIndex > 1 && mysteryIndex > knownIndex);
  const cellsOf = (line) => line.trim().split(/\s{2,}/);
  assert.equal(cellsOf(lines[knownIndex])[2], "FE, BE, Gen, Reasoning, Agentic");
  assert.equal(cellsOf(lines[mysteryIndex])[2], "-");

  const missing = await dispatch(["capabilities", "--json"], {
    repoRoot: mkdtempSync(join(tmpdir(), "rt-capabilities-missing-")),
  });
  assert.equal(missing.code, 3);
  assert.match(missing.stderr, /refresh/);
  const badSort = await dispatch(["capabilities", "--sort", "bogus"], deps);
  assert.equal(badSort.code, 2);
  assert.match(badSort.stderr, /sort/i);
});

test("capabilities sorts by percentile across scales and labels LB/BLM/SWE/LM values", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-capabilities-sort-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const fetchedAt = "2026-12-15T10:00:00.000Z";
  const metric = (value, scale, percentile, source, name) => ({
    value, scale, percentile, source, metric: name, date: "2026-12-01", confidence: "measured",
  });
  const empty = { general: null, reasoning: null, backend: null, frontend: null, multimodal: null, agentic: null };
  const capabilities = {
    "lb-top": {
      id: "lb-top", name: "LiveBench Top", provider: "opencode-go",
      facts: { context: 100000, price: { blendUsd: 1 } },
      scores: { ...empty, general: metric(75, "livebench-score", 100, "livebench", "composite") },
    },
    "blm-top": {
      id: "blm-top", name: "BenchLM Top", provider: "opencode-go",
      facts: { context: 200000, price: { blendUsd: 0.5 } },
      scores: { ...empty, general: metric(60, "benchlm-score", 100, "benchlm", "composite") },
    },
    "swe-top": {
      id: "swe-top", name: "SWE Top", provider: "opencode-go",
      facts: { context: 110000, price: { blendUsd: 0.9 } },
      scores: { ...empty, general: metric(72.5, "swebench-resolve", 100, "swebench-multilingual", "resolve") },
    },
    "blm-mid": {
      id: "blm-mid", name: "BenchLM Mid", provider: "opencode-go",
      facts: { context: 80000, price: { blendUsd: 0.8 } },
      scores: { ...empty, general: metric(40, "benchlm-score", 50, "benchlm", "composite") },
    },
    "lm-low": {
      id: "lm-low", name: "LM Low", provider: "opencode",
      facts: { context: 50000, price: { blendUsd: 0.2 } },
      scores: { ...empty, general: metric(1500, "lmarena-rating", 50, "lmarena", "webdev.overall") },
    },
    "unmeasured": {
      id: "unmeasured", name: "Unmeasured", provider: "opencode",
      facts: { context: 32000, price: { blendUsd: 0 } },
      scores: { ...empty },
    },
    "agent-small": {
      id: "agent-small", name: "Agent Small", provider: "opencode-go",
      facts: { context: 64000, price: { blendUsd: 0.3 } },
      scores: { ...empty, agentic: metric(0.33, "livebench-score", 75, "livebench", "long_agentic") },
    },
  };
  saveRanking(join(repo, ".opencode", "router-profiles"), {
    version: 1,
    fetchedAt,
    measured: true,
    offline: false,
    sources: [],
    inputs: {},
    rows: [],
    unranked: Object.keys(capabilities),
    capabilities,
  }, { now: () => new Date(fetchedAt) });
  const deps = { repoRoot: repo, now: () => new Date("2026-12-15T12:00:00Z") };

  const jsonOut = await dispatch(["capabilities", "--json"], deps);
  assert.equal(jsonOut.code, 0, jsonOut.stderr);
  const body = JSON.parse(jsonOut.stdout);
  assert.deepEqual(Object.keys(body.capabilities), [
    "lb-top", "blm-top", "swe-top", "blm-mid", "agent-small",
  ]);
  assert.equal(body.capabilities["lm-low"], undefined);
  assert.equal(body.capabilities.unmeasured, undefined);
  assert.equal(body.capabilities["lb-top"].rank, null);

  const humanOut = await dispatch(["capabilities", "--sort", "general"], deps);
  assert.equal(humanOut.code, 0, humanOut.stderr);
  const rows = humanOut.stdout.trim().split("\n").slice(2);
  const ids = ["lb-top", "blm-top", "swe-top", "blm-mid", "agent-small"];
  const rowIds = rows.map((line) => ids.find((id) => line.includes(id)));
  assert.deepEqual(rowIds, ["lb-top", "blm-top", "swe-top", "blm-mid", "agent-small"]);
  assert.doesNotMatch(humanOut.stdout, /lm-low|unmeasured/);
  const lbTop = rows.find((line) => line.includes("lb-top"));
  const blmTop = rows.find((line) => line.includes("blm-top"));
  const sweTop = rows.find((line) => line.includes("swe-top"));
  const cellsOf = (line) => line.trim().split(/\s{2,}/);
  assert.equal(cellsOf(lbTop)[2], "Gen");
  assert.equal(cellsOf(blmTop)[2], "Gen");
  assert.equal(cellsOf(sweTop)[2], "Gen");
  assert.equal(cellsOf(rows.find((line) => line.includes("agent-small")))[2], "Agentic");

  const agenticOut = await dispatch(["capabilities", "--sort", "agentic"], deps);
  assert.equal(agenticOut.code, 0, agenticOut.stderr);
  const agenticRows = agenticOut.stdout.trim().split("\n").slice(2);
  assert.match(agenticRows[0], /agent-small\b/);
  assert.equal(cellsOf(agenticRows[0])[2], "Agentic");
});

test("capabilities prints the OpenCode Go plan limit column", async () => {
  const repo = mkdtempSync(join(tmpdir(), "rt-capabilities-go-limit-"));
  mkdirSync(join(repo, ".git"), { recursive: true });
  const fetchedAt = "2026-12-15T10:00:00.000Z";
  const empty = { general: null, reasoning: null, backend: null, frontend: null, multimodal: null, agentic: null };
  const capabilities = {
    "kimi-k3": { id: "kimi-k3", name: "Kimi K3", provider: "opencode-go", facts: { context: 128000 }, scores: { ...empty } },
    "deepseek-v4.1-flash": {
      id: "deepseek-v4.1-flash", name: "DeepSeek V4.1 Flash", provider: "opencode-go",
      facts: { context: 128000 }, scores: { ...empty },
    },
    "beam-contributor": {
      id: "beam-contributor", name: "Beam Contributor", provider: "opencode-go",
      facts: { context: 128000 }, scores: { ...empty },
    },
    "big-pickle": {
      id: "big-pickle", name: "Big Pickle", provider: "opencode",
      facts: { context: 128000 }, scores: { ...empty },
    },
  };
  saveRanking(join(repo, ".opencode", "router-profiles"), {
    version: 1,
    fetchedAt,
    measured: true,
    offline: false,
    sources: [],
    inputs: {},
    rows: [],
    unranked: Object.keys(capabilities),
    capabilities,
  }, { now: () => new Date(fetchedAt) });
  const deps = { repoRoot: repo, now: () => new Date("2026-12-15T12:00:00Z") };

  const human = await dispatch(["capabilities"], deps);
  assert.equal(human.code, 0, human.stderr);
  const lines = human.stdout.trim().split("\n");
  assert.match(lines[0], /rank\s+model id\s+capabilities\s+context\s+go limit$/);
  assert.doesNotMatch(lines[0], /blend/);
  const cellsOf = (id) => {
    const line = lines.find((candidate) => new RegExp(`(^|\\s)${id}(\\s|$)`).test(candidate));
    return line?.trim().split(/\s{2,}/);
  };
  assert.equal(cellsOf("kimi-k3").at(-1), "≈3,293/wk (98/5h) · $15/mo");
  assert.equal(cellsOf("deepseek-v4.1-flash").at(-1), "≈1,454,880/wk (43,300/5h) · $100/mo");
  assert.equal(cellsOf("beam-contributor").at(-1), "∞");
  assert.equal(cellsOf("big-pickle"), undefined);
});

