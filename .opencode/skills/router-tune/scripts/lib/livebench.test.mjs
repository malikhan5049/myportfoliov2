import { test } from "node:test";
import assert from "node:assert/strict";
import {
  LIVEBENCH_RELEASES,
  parseLivebenchCsv,
  discoverLivebenchReleaseDate,
  fetchLivebench,
} from "./livebench.mjs";

const csvHeader = "model,long_agentic,reasoning,coding,browser,data_analysis,research,design";

const homeHtml = `<!doctype html><html><head><script defer src="/static/js/main.abcdef12.js"></script></head><body></body></html>`;
const releaseJs = `var Yt=["20261014","20261025","20261106"];`;

function textResponse(body, { ok = true, status = 200 } = {}) {
  return { ok, status, text: async () => body };
}

function fakeSiteFetch({ releaseDates = ["20261014", "20261025", "20261106"], csv = `${csvHeader}\nClaude Fable 5.2,0.8,0.7,0.9,0.5,0.6,0.4,0.3\n`, csvStatus = 200, failJs = false } = {}) {
  const calls = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    if (url === "https://livebench.ai/") return textResponse(homeHtml);
    if (url.includes("static/js/main")) {
      if (failJs) return textResponse("", { ok: false, status: 500 });
      return textResponse(`var Yt=${JSON.stringify(releaseDates)};`);
    }
    if (url.includes("/data/")) return textResponse(csv, { ok: csvStatus === 200, status: csvStatus });
    throw new Error(`unexpected fetch ${url}`);
  };
  return { fetchImpl, calls };
}

test("LIVEBENCH_RELEASES lists the supported release dates", () => {
  assert.deepEqual(LIVEBENCH_RELEASES, ["20261014", "20261025", "20261106"]);
});

test("parseLivebenchCsv maps columns, handles nulls and skips blank or invalid rows", () => {
  const csv = [
    csvHeader,
    "Claude Fable 5.2,0.8,0.7,0.9,0.5,0.6,0.4,0.3",
    "",
    ",,,,,,,",
    'GPT-6 Astra (High),1,0.2,n/a,,0.5,0.1,0.2',
    "Gemini Pro,0.1",
    "\"Model, With Comma\",0.1,0.2,0.3,0.4,0.5,0.6,0.7",
  ].join("\r\n");
  assert.deepEqual(parseLivebenchCsv(csv), [
    {
      slug: "claude-fable-5-2",
      longAgentic: 0.8,
      reasoning: 0.7,
      coding: 0.9,
      browser: 0.5,
      dataAnalysis: 0.6,
      research: 0.4,
      design: 0.3,
    },
    {
      slug: "gpt-6-astra",
      longAgentic: 1,
      reasoning: 0.2,
      coding: null,
      browser: null,
      dataAnalysis: 0.5,
      research: 0.1,
      design: 0.2,
    },
    {
      slug: "model-with-comma",
      longAgentic: 0.1,
      reasoning: 0.2,
      coding: 0.3,
      browser: 0.4,
      dataAnalysis: 0.5,
      research: 0.6,
      design: 0.7,
    },
  ]);
  assert.deepEqual(parseLivebenchCsv(""), []);
  assert.deepEqual(parseLivebenchCsv("not,a,valid,header\nfoo,1,2,3"), []);
});

test("discoverLivebenchReleaseDate extracts the max date from the main bundle", async () => {
  const { fetchImpl, calls } = fakeSiteFetch({ releaseDates: ["20261014", "20261201", "20261025"] });
  const date = await discoverLivebenchReleaseDate({ fetchImpl });
  assert.equal(date, "20261201");
  assert.equal(calls[0], "https://livebench.ai/");
  assert.equal(calls[1], "https://livebench.ai/static/js/main.abcdef12.js");
});

test("discoverLivebenchReleaseDate falls back to 20261106 on failure", async () => {
  const failing = async () => { throw new Error("network down"); };
  assert.equal(await discoverLivebenchReleaseDate({ fetchImpl: failing }), "20261106");
  const { fetchImpl } = fakeSiteFetch({ failJs: true });
  assert.equal(await discoverLivebenchReleaseDate({ fetchImpl }), "20261106");
  const noDates = async (url) => textResponse(url === "https://livebench.ai/" ? homeHtml : "var Yt=[];");
  assert.equal(await discoverLivebenchReleaseDate({ fetchImpl: noDates }), "20261106");
});

test("fetchLivebench fetches the discovered release CSV and parses items", async () => {
  const csv = [
    csvHeader,
    "Claude Fable 5.2,0.8,0.7,0.9,0.5,0.6,0.4,0.3",
    "GPT-6 Astra,0.9,0.8,0.7,0.6,0.5,0.4,0.3",
  ].join("\n");
  const { fetchImpl, calls } = fakeSiteFetch({ releaseDates: ["20261014", "20261106"], csv });
  const fixedNow = new Date("2026-12-16T10:00:00.000Z");
  const res = await fetchLivebench({ fetchImpl, now: () => fixedNow });
  assert.equal(res.status, "ok");
  assert.equal(res.releaseDate, "20261106");
  assert.equal(res.fetchedAt, "2026-12-16T10:00:00.000Z");
  assert.equal(res.items.length, 2);
  assert.deepEqual(res.items[0], {
    slug: "claude-fable-5-2",
    longAgentic: 0.8,
    reasoning: 0.7,
    coding: 0.9,
    browser: 0.5,
    dataAnalysis: 0.6,
    research: 0.4,
    design: 0.3,
  });
  assert.ok(calls.includes("https://livebench.ai/data/20261106/table.csv"));
});

test("fetchLivebench returns an error result on HTTP failure", async () => {
  const { fetchImpl } = fakeSiteFetch({ csvStatus: 503 });
  const res = await fetchLivebench({
    fetchImpl,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "error");
  assert.equal(res.releaseDate, "20261106");
  assert.equal(res.fetchedAt, "2026-12-16T10:00:00.000Z");
  assert.deepEqual(res.items, []);
  assert.match(res.error, /503/);
});

test("fetchLivebench returns an error result on network throw or empty CSV", async () => {
  const throwing = async (url) => {
    if (url === "https://livebench.ai/") return textResponse(homeHtml);
    if (url.includes("static/js/main")) return textResponse(releaseJs);
    throw new Error("socket reset");
  };
  const res = await fetchLivebench({
    fetchImpl: throwing,
    releaseDate: "20261106",
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "error");
  assert.deepEqual(res.items, []);
  assert.match(res.error, /socket reset/);

  const { fetchImpl } = fakeSiteFetch({ csv: `${csvHeader}\n` });
  const empty = await fetchLivebench({
    fetchImpl,
    releaseDate: "20261106",
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(empty.status, "error");
  assert.deepEqual(empty.items, []);
});
