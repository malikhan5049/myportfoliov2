import { test } from "node:test";
import assert from "node:assert/strict";
import {
  BENCHLM_API_URL,
  BENCHLM_CODING_MD_URL,
  parseBenchlmLeaderboard,
  parseBenchlmCodingMarkdown,
  fetchBenchlm,
} from "./benchlm.mjs";

function jsonResponse(payload, { ok = true, status = 200 } = {}) {
  return { ok, status, json: async () => payload };
}

function textResponse(body, { ok = true, status = 200 } = {}) {
  return { ok, status, text: async () => body };
}

test("parseBenchlmLeaderboard maps models and category scores", () => {
  const items = parseBenchlmLeaderboard({
    models: [
      {
        model: "Claude Fable 5.2",
        categoryScores: { coding: 81.2, agentic: 72.4, reasoning: 69 },
        overallScore: 78.9,
        evidenceStatus: "verified",
      },
      {
        model: "GPT-6 Astra",
        categoryScores: { coding: null, agentic: "82.5" },
        overallScore: null,
      },
      { model: "" },
      null,
    ],
  });
  assert.deepEqual(items, [
    {
      name: "Claude Fable 5.2",
      slug: "claude-fable-5-2",
      coding: 81.2,
      agentic: 72.4,
      reasoning: 69,
      overall: 78.9,
      evidenceStatus: "verified",
    },
    {
      name: "GPT-6 Astra",
      slug: "gpt-6-astra",
      coding: null,
      agentic: 82.5,
      reasoning: null,
      overall: null,
      evidenceStatus: null,
    },
  ]);
  assert.deepEqual(parseBenchlmLeaderboard(null), []);
});

test("parseBenchlmCodingMarkdown parses ranked table rows", () => {
  const md = [
    "| Rank | Model | Category | Score |",
    "| --- | --- | --- | --- |",
    "| 1 | [Claude Fable 5.2](/models/claude-fable-5-2) | Coding | 91.5 |",
    "| 2 | [GPT-6 Astra](/models/gpt-6-astra) | Coding | 88 |",
    "| n/a | [Broken](/models/broken) | Coding | 10 |",
    "| 3 | [No Score](/models/no-score) | Coding | n/a |",
  ].join("\n");
  assert.deepEqual(parseBenchlmCodingMarkdown(md), [
    { name: "Claude Fable 5.2", slug: "claude-fable-5-2", coding: 91.5 },
    { name: "GPT-6 Astra", slug: "gpt-6-astra", coding: 88 },
  ]);
  assert.deepEqual(parseBenchlmCodingMarkdown(""), []);
});

test("fetchBenchlm merges API items with markdown-only coding scores", async () => {
  const calls = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    if (url === BENCHLM_API_URL) {
      return jsonResponse({
        models: [
          {
            model: "Claude Fable 5.2",
            categoryScores: { coding: 80, agentic: 70, reasoning: 75 },
            overallScore: 78,
            evidenceStatus: "verified",
          },
        ],
      });
    }
    if (url === BENCHLM_CODING_MD_URL) {
      return textResponse([
        "| 1 | [Claude Fable 5.2](/models/claude-fable-5-2) | Coding | 91.5 |",
        "| 2 | [Solo Model](/models/solo-model) | Coding | 67.25 |",
      ].join("\n"));
    }
    throw new Error(`unexpected fetch ${url}`);
  };
  const res = await fetchBenchlm({
    fetchImpl,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "ok");
  assert.equal(res.fetchedAt, "2026-12-16T10:00:00.000Z");
  assert.equal(res.attribution, "Data from BenchLM.ai");
  assert.deepEqual(res.warnings, []);
  assert.equal(res.items.length, 2);
  assert.deepEqual(res.items[0], {
    name: "Claude Fable 5.2",
    slug: "claude-fable-5-2",
    coding: 80,
    agentic: 70,
    reasoning: 75,
    overall: 78,
    evidenceStatus: "verified",
  });
  assert.deepEqual(res.items[1], {
    name: "Solo Model",
    slug: "solo-model",
    coding: 67.25,
    agentic: null,
    reasoning: null,
    overall: null,
    evidenceStatus: null,
  });
  assert.deepEqual(calls, [BENCHLM_API_URL, BENCHLM_CODING_MD_URL]);
});

test("fetchBenchlm stays ok with a warning when markdown fails", async () => {
  const fetchImpl = async (url) => {
    if (url === BENCHLM_API_URL) {
      return jsonResponse({
        models: [{ model: "Claude Fable 5.2", categoryScores: { coding: 80 }, overallScore: 78 }],
      });
    }
    return textResponse("", { ok: false, status: 404 });
  };
  const res = await fetchBenchlm({
    fetchImpl,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "ok");
  assert.equal(res.items.length, 1);
  assert.equal(res.warnings.length, 1);
  assert.match(res.warnings[0], /markdown/i);
  assert.equal(res.attribution, "Data from BenchLM.ai");

  const throwingMd = async (url) => {
    if (url === BENCHLM_API_URL) {
      return jsonResponse({ models: [{ model: "Claude Fable 5.2", categoryScores: { coding: 80 } }] });
    }
    throw new Error("markdown timeout");
  };
  const res2 = await fetchBenchlm({
    fetchImpl: throwingMd,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res2.status, "ok");
  assert.match(res2.warnings[0], /markdown timeout/);
});

test("fetchBenchlm returns error when the API fails or is unparseable", async () => {
  const nonOk = async () => ({ ok: false, status: 502 });
  const res = await fetchBenchlm({
    fetchImpl: nonOk,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "error");
  assert.deepEqual(res.items, []);
  assert.equal(res.attribution, "Data from BenchLM.ai");
  assert.match(res.warnings[0], /502/);

  const badJson = async () => ({ ok: true, status: 200, json: async () => { throw new Error("invalid json"); } });
  const res2 = await fetchBenchlm({
    fetchImpl: badJson,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res2.status, "error");
  assert.deepEqual(res2.items, []);
  assert.match(res2.warnings[0], /invalid json/);

  const badShape = async () => jsonResponse({ unexpected: true });
  const res3 = await fetchBenchlm({
    fetchImpl: badShape,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res3.status, "error");
  assert.deepEqual(res3.items, []);
});
