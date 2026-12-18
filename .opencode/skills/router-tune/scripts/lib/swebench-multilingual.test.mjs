import { test } from "node:test";
import assert from "node:assert/strict";
import {
  SWEBENCH_MULTILINGUAL_URL,
  parseSwebenchMultilingualHtml,
  fetchSwebenchMultilingual,
} from "./swebench-multilingual.mjs";

const sampleHtml = `<!doctype html><html><body>
<table>
  <thead><tr><th>Rank</th><th>Model</th><th>Score</th></tr></thead>
  <tbody>
    <tr class="group border-b border-gray-800">
      <td>1</td>
      <td><a class="text-blue-400" href="/models/claude-fable-5-2">Claude Fable 5.2</a></td>
      <td><span class="text-xs">48.3%</span></td>
      <td class="p-2"><button class="rounded bg-gray-900">0.966</button></td>
    </tr>
    <tr class="group border-b border-gray-800">
      <td>2</td>
      <td><a class="text-blue-400" href="/models/gpt-6-astra">GPT-6 &amp; <span>Astra</span></a></td>
      <td class="p-2"><button class="rounded bg-gray-900">0.912</button></td>
    </tr>
    <tr class="group border-b border-gray-800">
      <td>3</td>
      <td><a class="text-blue-400" href="/models/claude-fable-5-2">Claude Fable 5.2 duplicate</a></td>
      <td class="p-2"><button class="rounded bg-gray-900">0.5</button></td>
    </tr>
    <tr class="group border-b">
      <td>4</td>
      <td>Header without link</td>
    </tr>
    <tr class="group border-b border-gray-800">
      <td>5</td>
      <td><a class="text-blue-400" href="/models/no-score-model">No Score</a></td>
      <td>n/a</td>
    </tr>
  </tbody>
</table>
</body></html>`;

function textResponse(body, { ok = true, status = 200 } = {}) {
  return { ok, status, text: async () => body };
}

test("parseSwebenchMultilingualHtml extracts, cleans and dedupes model rows", () => {
  assert.deepEqual(parseSwebenchMultilingualHtml(sampleHtml), [
    { slug: "claude-fable-5-2", name: "Claude Fable 5.2", score: 0.966 },
    { slug: "gpt-6-astra", name: "GPT-6 & Astra", score: 0.912 },
  ]);
  assert.deepEqual(parseSwebenchMultilingualHtml("<table></table>"), []);
});

test("fetchSwebenchMultilingual returns parsed rows on success", async () => {
  const calls = [];
  const fetchImpl = async (url) => {
    calls.push(url);
    return textResponse(sampleHtml);
  };
  const res = await fetchSwebenchMultilingual({
    fetchImpl,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "ok");
  assert.equal(res.fetchedAt, "2026-12-16T10:00:00.000Z");
  assert.deepEqual(res.items, [
    { slug: "claude-fable-5-2", name: "Claude Fable 5.2", score: 0.966 },
    { slug: "gpt-6-astra", name: "GPT-6 & Astra", score: 0.912 },
  ]);
  assert.deepEqual(calls, [SWEBENCH_MULTILINGUAL_URL]);
});

test("fetchSwebenchMultilingual returns error on HTTP failure", async () => {
  const res = await fetchSwebenchMultilingual({
    fetchImpl: async () => textResponse("", { ok: false, status: 500 }),
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "error");
  assert.equal(res.fetchedAt, "2026-12-16T10:00:00.000Z");
  assert.deepEqual(res.items, []);
  assert.match(res.error, /500/);
});

test("fetchSwebenchMultilingual returns error on network throw or zero items", async () => {
  const throwing = async () => { throw new Error("connection refused"); };
  const res = await fetchSwebenchMultilingual({
    fetchImpl: throwing,
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(res.status, "error");
  assert.deepEqual(res.items, []);
  assert.match(res.error, /connection refused/);

  const empty = await fetchSwebenchMultilingual({
    fetchImpl: async () => textResponse("<html><body>no rows</body></html>"),
    now: () => new Date("2026-12-16T10:00:00.000Z"),
  });
  assert.equal(empty.status, "error");
  assert.deepEqual(empty.items, []);
});
