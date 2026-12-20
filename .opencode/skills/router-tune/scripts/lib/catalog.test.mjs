import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { blendUsd, normalizeItems, resolveConfigId, catalogSha256, fetchCatalogs } from "./catalog.mjs";

const payload = JSON.parse(readFileSync(new URL("../../fixtures/catalog-sample.json", import.meta.url)));

test("normalises an OpenAI-shaped list into Model records", () => {
  const models = normalizeItems("opencode-go", payload);
  const m = models.find((x) => x.id === "deepseek-v4.1-flash");
  assert.equal(m.configId, "opencode-go/deepseek-v4.1-flash");
  assert.equal(m.provider, "opencode-go");
  assert.equal(m.context, 128000);
  assert.equal(m.inUsd, 0.12);
  assert.equal(m.outUsd, 0.48);
  assert.equal(m.monthlyUsage, 15);
  assert.equal(m.family, "deepseek");
  assert.deepEqual(m.outputModalities, ["text"]);
  assert.equal(m.reasoningEffort, null);
  assert.equal(m.structuredOutput, null);
  assert.equal(m.openWeights, null);
  assert.equal(m.knowledge, null);
});

test("retains extra raw metadata fields with safe defaults", () => {
  const payload2 = {
    data: [{
      id: "meta-model",
      type: "chat",
      name: "Meta Model",
      limit: { context: 200000 },
      modalities: { input: ["text", "image"], output: ["text", "image"] },
      capabilities: {
        tools: { supported: true },
        reasoning: { supported: true, effort: ["low", "medium", "high"] },
        structured_output: true,
      },
      open_weights: false,
      knowledge: "2025-06",
      family: "meta",
      cost: { text: { input: { price: 1 }, output: { price: 2 } } },
    }],
  };
  const m = normalizeItems("opencode-go", payload2)[0];
  assert.deepEqual(m.modalities, ["text", "image"]);
  assert.deepEqual(m.outputModalities, ["text", "image"]);
  assert.equal(m.reasoning, true);
  assert.deepEqual(m.reasoningEffort, ["low", "medium", "high"]);
  assert.equal(m.structuredOutput, true);
  assert.equal(m.openWeights, false);
  assert.equal(m.knowledge, "2025-06");
  assert.equal(m.family, "meta");
});

test("blended cost weights output at 75%", () => {
  assert.equal(blendUsd({ inUsd: 0.3, outUsd: 1.2 }), 0.975);
});

test("free models blend to zero", () => {
  assert.equal(blendUsd({ inUsd: 0, outUsd: 0 }), 0);
});

test("skips non-chat items", () => {
  const models = normalizeItems("opencode", payload);
  assert.equal(models.some((x) => x.id === "grok-imagine-image-2.0"), false);
});

test("sha256 is stable across key order", () => {
  assert.equal(catalogSha256({ a: 1, b: 2 }), catalogSha256({ b: 2, a: 1 }));
});

test("resolveConfigId keeps the provider prefix exactly once", () => {
  assert.equal(resolveConfigId("opencode-go", "glm-5.3"), "opencode-go/glm-5.3");
});

test("fetchCatalogs rejects a catalog that came back without any prices", async () => {
  const noPrices = { object: "list", data: [{ id: "x", type: "chat", limit: { context: 1000 }, cost: {} }] };
  const fetchImpl = async () => ({ ok: true, json: async () => noPrices });
  await assert.rejects(() => fetchCatalogs({ fetchImpl }), /price/i);
});


test("captures privacy flags so training models can be excluded", () => {
  const payload2 = { data: [{ id: "m", type: "chat", cost: { text: { input: { price: 1 }, output: { price: 1 } } }, go: { monthly_usage: { go: 10 }, training: true, zdr: false, limited_regions: true } }] };
  const m = normalizeItems("opencode-go", payload2)[0];
  assert.equal(m.training, true);
  assert.equal(m.zdr, false);
  assert.equal(m.limitedRegions, true);
});
