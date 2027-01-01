import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { catalogSha256, isAccessibleModel } from "./catalog.mjs";
import {
  PROVIDERS,
  PROVIDER_IDS,
  fetchProviderCatalog,
  getProvider,
  normalizeModelsDevCopilotCatalog,
  probeOpenCodeCopilotModels,
} from "./providers.mjs";

const modelsDevPayload = JSON.parse(
  readFileSync(new URL("../../fixtures/models-dev-copilot-sample.json", import.meta.url), "utf8"),
);
const opencodeModelsOutput = readFileSync(
  new URL("../../fixtures/opencode-models-copilot.txt", import.meta.url),
  "utf8",
);
const sampleCatalog = JSON.parse(
  readFileSync(new URL("../../fixtures/catalog-sample.json", import.meta.url), "utf8"),
);
const FIXED_NOW = () => new Date("2027-01-01T12:00:00.000Z");

async function fixtureAvailableIds() {
  return probeOpenCodeCopilotModels({
    execFileImpl: async () => ({ stdout: opencodeModelsOutput, stderr: "" }),
  });
}

test("provider registry exposes opencode-go, opencode and github-copilot descriptors", () => {
  assert.deepEqual([...PROVIDER_IDS].sort(), ["github-copilot", "opencode", "opencode-go"]);
  assert.equal(PROVIDERS["opencode-go"].url, "https://opencode.ai/inference/go/v1/models");
  assert.equal(PROVIDERS.opencode.url, "https://opencode.ai/inference/v1/models");
  assert.equal(PROVIDERS["github-copilot"].url, "https://models.dev/api.json");
  assert.equal(PROVIDERS["opencode-go"].costPolicy, "go-monthly");
  assert.equal(PROVIDERS["github-copilot"].costPolicy, "blend-proxy");
  assert.equal(PROVIDERS["github-copilot"].requiresAvailabilityProbe, true);
  assert.equal(getProvider("github-copilot"), PROVIDERS["github-copilot"]);
  assert.throws(() => getProvider("missing"), /unknown provider: missing/);
});

test("probeOpenCodeCopilotModels parses opencode models output and drops auto", async () => {
  let seen;
  const execFileImpl = async (file, args, options) => {
    seen = { file, args, options };
    return { stdout: opencodeModelsOutput, stderr: "" };
  };
  const ids = await probeOpenCodeCopilotModels({ execFileImpl, timeoutMs: 1234 });

  assert.equal(seen.file, "opencode");
  assert.deepEqual(seen.args, ["models"]);
  assert.equal(seen.options.timeout, 1234);
  assert.ok(ids.includes("gpt-5.2"));
  assert.ok(ids.includes("claude-opus-4.1"));
  assert.equal(ids.includes("auto"), false);
  assert.equal(ids.includes("deepseek-v4.1-flash"), false);
  assert.equal(ids.includes("hy4-flash-free"), false);
  assert.equal(new Set(ids).size, ids.length);
});

test("probeOpenCodeCopilotModels supports callback-style execFile injection", async () => {
  const execFileImpl = (file, args, options, callback) => {
    callback(null, "github-copilot/gpt-5.2\n", "");
  };
  const ids = await probeOpenCodeCopilotModels({ execFileImpl });
  assert.deepEqual(ids, ["gpt-5.2"]);
});

test("probe fails on empty or malformed opencode models output", async () => {
  const empty = async () => ({ stdout: "   \n\n", stderr: "" });
  await assert.rejects(() => probeOpenCodeCopilotModels({ execFileImpl: empty }), /malformed `opencode models` output: empty/i);
  const malformed = async () => ({ stdout: "not a model list\n", stderr: "" });
  await assert.rejects(() => probeOpenCodeCopilotModels({ execFileImpl: malformed }), /malformed `opencode models` output/i);
});

test("probe fails when opencode models exposes no selectable github-copilot models", async () => {
  const noCopilot = async () => ({ stdout: "opencode-go/deepseek-v4.1-flash\n", stderr: "" });
  await assert.rejects(
    () => probeOpenCodeCopilotModels({ execFileImpl: noCopilot }),
    /no selectable github-copilot models/i,
  );
  const autoOnly = async () => ({ stdout: "github-copilot/auto\n", stderr: "" });
  await assert.rejects(
    () => probeOpenCodeCopilotModels({ execFileImpl: autoOnly }),
    /no selectable github-copilot models/i,
  );
});

test("probe wraps execFile failures and timeouts with diagnostics", async () => {
  const failing = async () => {
    throw Object.assign(new Error("spawn opencode ENOENT"), { code: "ENOENT" });
  };
  await assert.rejects(
    () => probeOpenCodeCopilotModels({ execFileImpl: failing }),
    /opencode models failed: .*ENOENT/,
  );
  const timeout = async () => {
    throw Object.assign(new Error("killed"), { killed: true, signal: "SIGTERM" });
  };
  await assert.rejects(
    () => probeOpenCodeCopilotModels({ execFileImpl: timeout, timeoutMs: 50 }),
    /opencode models timed out after 50ms/,
  );
});

test("normalizes models.dev github-copilot fixture into catalog models", async () => {
  const availableIds = await fixtureAvailableIds();
  const catalog = normalizeModelsDevCopilotCatalog(modelsDevPayload, { availableIds, now: FIXED_NOW });

  assert.equal(catalog.fetchedAt, "2027-01-01T12:00:00.000Z");
  assert.match(catalog.sha256, /^[0-9a-f]{64}$/);
  assert.deepEqual(
    catalog.models.map((m) => m.id).sort(),
    ["claude-opus-4.1", "claude-sonnet-4.5", "gemini-3-pro", "gpt-3.5-turbo", "gpt-4o", "gpt-5.2", "gpt-5.2-mini"].sort(),
  );

  const m = catalog.models.find((x) => x.id === "gpt-5.2");
  assert.equal(m.provider, "github-copilot");
  assert.equal(m.configId, "github-copilot/gpt-5.2");
  assert.equal(m.name, "GPT-5.2");
  assert.equal(m.context, 400000);
  assert.equal(m.tools, true);
  assert.equal(m.reasoning, true);
  assert.deepEqual(m.modalities, ["text", "image/png"]);
  assert.deepEqual(m.outputModalities, ["text"]);
  assert.equal(m.reasoningEffort, null);
  assert.equal(m.structuredOutput, null);
  assert.equal(m.openWeights, false);
  assert.equal(m.knowledge, null);
  assert.equal(m.family, "gpt-5");
  assert.equal(m.inUsd, 1.25);
  assert.equal(m.outUsd, 10);
  assert.equal(m.blendUsd, 7.8125);
  assert.equal(m.monthlyUsage, null);
  assert.equal(m.training, false);
  assert.equal(m.trainingKnown, false);
  assert.equal(m.zdr, null);
  assert.equal(m.limitedRegions, false);
  assert.equal(m.releaseDate, "2026-08-01");
  assert.equal(m.deprecated, false);
  assert.equal(isAccessibleModel(m), true);

  const toolLess = catalog.models.find((x) => x.id === "gpt-4o");
  assert.equal(toolLess.tools, false);
  const deprecated = catalog.models.find((x) => x.id === "gpt-3.5-turbo");
  assert.equal(deprecated.deprecated, true);
});

test("availability join keeps only selectable models and drops auto", async () => {
  const availableIds = await fixtureAvailableIds();
  const catalog = normalizeModelsDevCopilotCatalog(modelsDevPayload, { availableIds, now: FIXED_NOW });
  const ids = catalog.models.map((m) => m.id);

  assert.equal(ids.includes("auto"), false);
  assert.equal(ids.includes("gemini-3-flash"), false);
  assert.equal(ids.includes("unknown-to-models-dev"), false);
  assert.ok(ids.includes("claude-sonnet-4.5"));

  const explicit = normalizeModelsDevCopilotCatalog(modelsDevPayload, {
    availableIds: new Set(["auto", "github-copilot/gpt-5.2"]),
    now: FIXED_NOW,
  });
  assert.deepEqual(explicit.models.map((m) => m.id), ["gpt-5.2"]);
});

test("missing cost becomes blendUsd null and is not selectable", () => {
  const catalog = normalizeModelsDevCopilotCatalog(modelsDevPayload, {
    availableIds: ["claude-opus-4.1", "gpt-5.2"],
    now: FIXED_NOW,
  });
  const unpriced = catalog.models.find((m) => m.id === "claude-opus-4.1");
  assert.ok(unpriced);
  assert.equal(unpriced.inUsd, null);
  assert.equal(unpriced.outUsd, null);
  assert.equal(unpriced.blendUsd, null);
  assert.equal(isAccessibleModel(unpriced), false);

  const priced = catalog.models.find((m) => m.id === "gpt-5.2");
  assert.equal(isAccessibleModel(priced), true);
});

test("normalize rejects malformed payloads and empty availability sets", () => {
  assert.throws(
    () => normalizeModelsDevCopilotCatalog(null, { availableIds: ["x"], now: FIXED_NOW }),
    /missing github-copilot\.models/i,
  );
  assert.throws(
    () => normalizeModelsDevCopilotCatalog({ "github-copilot": {} }, { availableIds: ["x"], now: FIXED_NOW }),
    /missing github-copilot\.models/i,
  );
  assert.throws(
    () => normalizeModelsDevCopilotCatalog({ "github-copilot": { models: {} } }, { availableIds: ["x"], now: FIXED_NOW }),
    /empty/i,
  );
  assert.throws(
    () => normalizeModelsDevCopilotCatalog(modelsDevPayload, { availableIds: undefined, now: FIXED_NOW }),
    /availableIds/i,
  );
  assert.throws(
    () => normalizeModelsDevCopilotCatalog(modelsDevPayload, { availableIds: ["unknown-model"], now: FIXED_NOW }),
    /no models available/i,
  );
});

test("fetchProviderCatalog joins github-copilot models.dev data with opencode availability", async () => {
  const calls = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    return { ok: true, status: 200, json: async () => modelsDevPayload };
  };
  const execFileImpl = async () => ({ stdout: opencodeModelsOutput, stderr: "" });

  const catalog = await fetchProviderCatalog("github-copilot", { fetchImpl, execFileImpl, now: FIXED_NOW });

  assert.deepEqual(calls, ["https://models.dev/api.json"]);
  assert.equal(catalog.fetchedAt, "2027-01-01T12:00:00.000Z");
  assert.match(catalog.sha256, /^[0-9a-f]{64}$/);
  assert.deepEqual(
    catalog.models.map((m) => m.id).sort(),
    ["claude-sonnet-4.5", "gemini-3-pro", "gpt-3.5-turbo", "gpt-4o", "gpt-5.2", "gpt-5.2-mini"].sort(),
  );
  assert.equal(catalog.models.some((m) => m.id === "claude-opus-4.1"), false);
  assert.equal(catalog.models.some((m) => m.id === "auto"), false);
  assert.equal(
    catalogSha256({ fetchedAt: catalog.fetchedAt, models: catalog.models }),
    catalog.sha256,
  );
});

test("fetchProviderCatalog fails clearly on models.dev HTTP errors and probe failures", async () => {
  const failingFetch = async () => ({ ok: false, status: 503, json: async () => ({}) });
  await assert.rejects(
    () => fetchProviderCatalog("github-copilot", {
      fetchImpl: failingFetch,
      execFileImpl: async () => ({ stdout: opencodeModelsOutput, stderr: "" }),
    }),
    /catalog fetch failed for github-copilot: HTTP 503/,
  );

  const okFetch = async () => ({ ok: true, status: 200, json: async () => modelsDevPayload });
  await assert.rejects(
    () => fetchProviderCatalog("github-copilot", {
      fetchImpl: okFetch,
      execFileImpl: async () => ({ stdout: "github-copilot/auto\n", stderr: "" }),
    }),
    /no selectable github-copilot models/,
  );
});

test("fetchProviderCatalog fetches opencode sources and preserves existing catalog behavior", async () => {
  const seen = [];
  const fetchImpl = async (url) => {
    seen.push(url);
    return { ok: true, status: 200, json: async () => sampleCatalog };
  };

  const go = await fetchProviderCatalog("opencode-go", { fetchImpl, now: FIXED_NOW });
  assert.deepEqual(seen, ["https://opencode.ai/inference/go/v1/models"]);
  assert.equal(go.fetchedAt, "2027-01-01T12:00:00.000Z");
  assert.deepEqual(go.models.map((m) => m.id).sort(), ["deepseek-v4.1-flash", "glm-5.3", "hy4-flash-free"]);
  assert.equal(go.models.find((m) => m.id === "deepseek-v4.1-flash").blendUsd, 0.39);

  const open = await fetchProviderCatalog("opencode", { fetchImpl, now: FIXED_NOW });
  assert.equal(open.models.length, 1);
  assert.equal(open.models[0].id, "hy4-flash-free");

  await assert.rejects(() => fetchProviderCatalog("nope", { fetchImpl }), /unknown provider: nope/);
});

test("fetchProviderCatalog rejects an opencode-go source with no prices", async () => {
  const noPrices = { object: "list", data: [{ id: "x", type: "chat", limit: { context: 1000 }, cost: {} }] };
  const fetchImpl = async () => ({ ok: true, json: async () => noPrices });
  await assert.rejects(() => fetchProviderCatalog("opencode-go", { fetchImpl }), /price/i);
});
