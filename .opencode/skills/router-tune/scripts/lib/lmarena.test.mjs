import { test } from "node:test";
import assert from "node:assert/strict";
import { LMARENA_CONFIGS, parseArenaRows, fetchLmArena } from "./lmarena.mjs";

function arenaRow(modelName, category = "overall", rating = 1500, rank = 1) {
  return { model_name: modelName, organization: "o", rating, rank, category, leaderboard_publish_date: "2026-11-22" };
}

function pagePayload(rows, total = rows.length) {
  return {
    ok: true,
    json: async () => ({
      num_rows_total: total,
      rows: rows.map((row) => ({ row })),
    }),
  };
}

test("LMARENA_CONFIGS defaults to webdev only", () => {
  assert.deepEqual(LMARENA_CONFIGS, ["webdev"]);
});

test("parseArenaRows filters overall and maps rating or score", () => {
  const rows = parseArenaRows([
    { model_name: "Model A (High)", organization: "org", rating: 1500, rank: 1, category: "overall", leaderboard_publish_date: "2026-11-22" },
    { model_name: "Model B", organization: "org", score: 0.61, rank: 2, category: "overall", leaderboard_publish_date: "2026-11-22" },
    { model_name: "Model A (High)", organization: "org", rating: 1400, rank: 1, category: "coding", leaderboard_publish_date: "2026-11-22" },
  ]);
  assert.deepEqual(rows, [
    { modelName: "Model A (High)", organization: "org", rating: 1500, rank: 1, category: "overall", publishDate: "2026-11-22" },
    { modelName: "Model B", organization: "org", rating: 0.61, rank: 2, category: "overall", publishDate: "2026-11-22" },
  ]);
});

test("fetchLmArena uses filtered pagination, dedupes and isolates config failures", async () => {
  const calls = [];
  const sleeps = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    if (url.includes("config=agent")) return { ok: false, status: 503 };
    const parsed = new URL(url);
    const offset = Number(parsed.searchParams.get("offset"));
    if (parsed.searchParams.get("where") !== "\"category\"='overall'") {
      throw new Error(`expected filtered overall query, got ${url}`);
    }
    if (offset === 0) {
      const rows = [arenaRow("A", "overall", 1500, 1)];
      for (let i = 0; i < 99; i += 1) rows.push(arenaRow(`P${i}`, "overall", 1400 - i, i + 2));
      return pagePayload(rows, 11389);
    }
    return pagePayload([arenaRow("A", "overall", 1500, 1), arenaRow("B", "overall", 1300, 3)], 11389);
  };
  const res = await fetchLmArena({
    fetchImpl,
    configs: ["agent", "webdev"],
    hfToken: null,
    pageDelayMs: 0,
    sleepImpl: async (ms) => sleeps.push(ms),
  });
  assert.equal(res.status, "partial");
  assert.deepEqual(res.configs.agent.status, "error");
  assert.equal(res.configs.webdev.status, "ok");
  const names = res.configs.webdev.items.map((r) => r.modelName);
  assert.equal(names.length, 101);
  assert.ok(names.includes("A") && names.includes("B"));
  assert.equal(names.filter((name) => name === "A").length, 1);
  assert.equal(res.configs.webdev.publishDate, "2026-11-22");
  assert.equal(res.configs.webdev.categories, undefined);
  assert.ok(res.warnings.some((w) => w.includes("agent")));
  assert.equal(calls.filter((u) => u.includes("config=webdev")).length, 2);
  assert.equal(calls.filter((u) => u.includes("config=agent")).length, 7);
  assert.deepEqual(sleeps, [2000, 4000, 8000, 16000, 32000, 60000]);
  for (const url of calls) {
    const parsed = new URL(url);
    assert.equal(parsed.searchParams.get("length"), "100");
    assert.ok(parsed.searchParams.get("where"));
  }
});

test("fetchLmArena retries HTTP 429 honoring Retry-After via injected sleep", async () => {
  const sleeps = [];
  let attempts = 0;
  const fetchImpl = async () => {
    attempts += 1;
    if (attempts === 1) {
      return {
        ok: false,
        status: 429,
        headers: { get: (name) => (name.toLowerCase() === "retry-after" ? "2" : null) },
      };
    }
    return pagePayload([arenaRow("A")], 1);
  };
  const res = await fetchLmArena({
    fetchImpl,
    hfToken: null,
    pageDelayMs: 0,
    sleepImpl: async (ms) => sleeps.push(ms),
  });
  assert.equal(res.status, "ok");
  assert.equal(attempts, 2);
  assert.deepEqual(sleeps, [2000]);
  assert.deepEqual(res.configs.webdev.items.map((r) => r.modelName), ["A"]);
});

test("fetchLmArena retries thrown network errors with clamped exponential backoff", async () => {
  const sleeps = [];
  let attempts = 0;
  const fetchImpl = async () => {
    attempts += 1;
    if (attempts <= 2) throw new Error("socket hang up");
    return pagePayload([arenaRow("A")], 1);
  };
  const res = await fetchLmArena({
    fetchImpl,
    hfToken: null,
    pageDelayMs: 0,
    maxRetries: 3,
    retryBaseMs: 500,
    maxRetryDelayMs: 800,
    sleepImpl: async (ms) => sleeps.push(ms),
  });
  assert.equal(res.status, "ok");
  assert.equal(attempts, 3);
  assert.deepEqual(sleeps, [500, 800]);
});

test("fetchLmArena reports exhausted retries per config with status error", async () => {
  const sleeps = [];
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    return { ok: false, status: 429 };
  };
  const res = await fetchLmArena({
    fetchImpl,
    hfToken: null,
    pageDelayMs: 0,
    sleepImpl: async (ms) => sleeps.push(ms),
  });
  assert.equal(res.status, "error");
  assert.equal(calls, 7);
  assert.deepEqual(sleeps, [2000, 4000, 8000, 16000, 32000, 60000]);
  assert.equal(res.configs.webdev.status, "error");
  assert.match(res.warnings[0], /LMArena webdev failed: HTTP 429 at offset 0 after 7 attempts/);
});

test("fetchLmArena fetches only webdev overall rows and never extra categories", async () => {
  const calls = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    const parsed = new URL(url);
    assert.equal(parsed.searchParams.get("config"), "webdev");
    assert.equal(parsed.searchParams.get("where"), "\"category\"='overall'");
    return pagePayload([arenaRow("A", "overall", 1500, 1)], 1);
  };
  const res = await fetchLmArena({
    fetchImpl,
    hfToken: null,
    categories: { webdev: ["coding", "expert"] },
    pageDelayMs: 0,
    sleepImpl: async () => {},
  });
  assert.equal(res.status, "ok");
  assert.deepEqual(Object.keys(res.configs), ["webdev"]);
  const entry = res.configs.webdev;
  assert.deepEqual(entry.items.map((r) => r.modelName), ["A"]);
  assert.equal(entry.categories, undefined);
  assert.equal(entry.publishDate, "2026-11-22");
  assert.equal(calls.length, 1);
});
