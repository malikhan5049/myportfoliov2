// OpenCode Go plan limits (Go plan, not Go Plus), keyed by catalog model id.
// requestsPer5h is the estimated request allowance per 5 hours; monthlyUsd is the
// monthly usage allowance. `limitedTime: true` marks models with no finite limit
// while the promotion runs (both requests/5h and monthly).
export const GO_PLAN_LIMITS = {
  "kimi-k3": { requestsPer5h: 98, monthlyUsd: 15 },
  "gemini-4-argon": { requestsPer5h: 142, monthlyUsd: 15 },
  "qwen3.8-max": { requestsPer5h: 162, monthlyUsd: 15 },
  "grok-4.7": { requestsPer5h: 169, monthlyUsd: 15 },
  "glm-5.4": { requestsPer5h: 198, monthlyUsd: 15 },
  "qwen4-max": { requestsPer5h: 463, monthlyUsd: 15 },
  "kimi-k3.1-pro": { requestsPer5h: 588, monthlyUsd: 60 },
  "minimax-m4": { requestsPer5h: 790, monthlyUsd: 15 },
  "deepseek-v4-pro": { requestsPer5h: 1040, monthlyUsd: 15 },
  "step-5": { requestsPer5h: 1700, monthlyUsd: 60 },
  "gpt-5.6-luna": { requestsPer5h: 2050, monthlyUsd: 15 },
  "glm-5.3": { requestsPer5h: 2640, monthlyUsd: 200 },
  "hy4": { requestsPer5h: 2710, monthlyUsd: 60 },
  "minimax-m3": { requestsPer5h: 3210, monthlyUsd: 60 },
  "mimo-v2.6-pro": { requestsPer5h: 3260, monthlyUsd: 15 },
  "claude-haiku-5-5": { requestsPer5h: 3850, monthlyUsd: 15 },
  "minimax-m3.1-flash": { requestsPer5h: 3880, monthlyUsd: 20 },
  "gpt-6-luna": { requestsPer5h: 4230, monthlyUsd: 15 },
  "deepseek-v4.1-flash-fast": { requestsPer5h: 4300, monthlyUsd: 20 },
  "qwen3.7-plus": { requestsPer5h: 4310, monthlyUsd: 60 },
  "qwen3.8-flash": { requestsPer5h: 5400, monthlyUsd: 30 },
  "glm-5.3-flash": { requestsPer5h: 6320, monthlyUsd: 60 },
  "longcat-2.5": { requestsPer5h: 11400, monthlyUsd: 60 },
  "mimo-v2.6-flash": { requestsPer5h: 30100, monthlyUsd: 60 },
  "deepseek-v4.1-flash": { requestsPer5h: 43300, monthlyUsd: 100 },
  "muse-ember-1.1": { requestsPer5h: 43900, monthlyUsd: 60 },
  "hy4-flash": { requestsPer5h: 60700, monthlyUsd: 100 },
  "beam-contributor": { limitedTime: true },
  "iceman-contributor-free": { limitedTime: true },
  "subq-savant-1.4-free": { limitedTime: true },
};

export function formatGoLimit(id) {
  const limit = GO_PLAN_LIMITS[id];
  if (!limit) return "-";
  if (limit.limitedTime) return "∞";
  const format = (value) => new Intl.NumberFormat("en-US").format(value);
  const weekly = Math.round(limit.requestsPer5h * 33.6);
  return `≈${format(weekly)}/wk (${format(limit.requestsPer5h)}/5h) · $${limit.monthlyUsd}/mo`;
}
