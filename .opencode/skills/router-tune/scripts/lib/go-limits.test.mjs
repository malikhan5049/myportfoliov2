import { test } from "node:test";
import assert from "node:assert/strict";
import { GO_PLAN_LIMITS, formatGoLimit } from "./go-limits.mjs";

test("formatGoLimit renders finite Go plan limits with separators", () => {
  assert.equal(formatGoLimit("kimi-k3"), "≈3,293/wk (98/5h) · $15/mo");
  assert.equal(formatGoLimit("deepseek-v4.1-flash-fast"), "≈144,480/wk (4,300/5h) · $20/mo");
  assert.equal(formatGoLimit("hy4-flash"), "≈2,039,520/wk (60,700/5h) · $100/mo");
});

test("formatGoLimit renders limited-time models as infinity and unlisted models as dash", () => {
  assert.equal(formatGoLimit("beam-contributor"), "∞");
  assert.equal(formatGoLimit("iceman-contributor-free"), "∞");
  assert.equal(formatGoLimit("subq-savant-1.4-free"), "∞");
  assert.equal(formatGoLimit("big-pickle"), "-");
  assert.equal(formatGoLimit("unknown-model"), "-");
});

test("every Go plan limit entry has a valid shape", () => {
  for (const [id, limit] of Object.entries(GO_PLAN_LIMITS)) {
    if (limit.limitedTime) {
      assert.deepEqual(limit, { limitedTime: true }, id);
    } else {
      assert.ok(Number.isInteger(limit.requestsPer5h) && limit.requestsPer5h > 0, id);
      assert.ok(Number.isInteger(limit.monthlyUsd) && limit.monthlyUsd > 0, id);
    }
  }
});
