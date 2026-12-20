export const BENCHLM_API_URL = "https://benchlm.ai/api/data/leaderboard";
export const BENCHLM_CODING_MD_URL = "https://benchlm.ai/md/coding.md";
export const BENCHLM_ATTRIBUTION = "Data from BenchLM.ai";

const DEFAULT_NOW = () => new Date();

export function normaliseModelSlug(text) {
  let value = String(text ?? "").toLowerCase();
  const slash = value.lastIndexOf("/");
  if (slash >= 0) value = value.slice(slash + 1);
  value = value.replace(/\([^)]*\)/g, " ");
  return value.replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "");
}

function toNumber(value) {
  if (value == null) return null;
  if (typeof value === "number") return Number.isFinite(value) ? value : null;
  if (typeof value === "string") {
    const text = value.trim();
    if (!text) return null;
    const parsed = Number(text);
    return Number.isFinite(parsed) ? parsed : null;
  }
  return null;
}

export function parseBenchlmLeaderboard(payload) {
  const models = Array.isArray(payload?.models) ? payload.models : [];
  const items = [];
  for (const entry of models) {
    if (!entry || typeof entry !== "object") continue;
    const name = String(entry.model ?? entry.name ?? "").trim();
    const slug = normaliseModelSlug(name || entry.slug);
    if (!name || !slug) continue;
    const scores = entry.categoryScores && typeof entry.categoryScores === "object"
      ? entry.categoryScores
      : {};
    items.push({
      name,
      slug,
      coding: toNumber(scores.coding),
      agentic: toNumber(scores.agentic ?? scores.long_agentic ?? scores.agentic_coding),
      reasoning: toNumber(scores.reasoning),
      overall: toNumber(entry.overallScore ?? entry.overall_score),
      evidenceStatus: entry.evidenceStatus ?? entry.evidence_status ?? null,
    });
  }
  return items;
}

export function parseBenchlmCodingMarkdown(md) {
  const text = String(md ?? "");
  const pattern = /^\|\s*\d+\s*\|\s*\[([^\]]+)\]\(\/models\/([^)]+)\)\s*\|[^|]*\|\s*([0-9.]+)\s*\|/gm;
  const items = [];
  for (const match of text.matchAll(pattern)) {
    const name = match[1].trim();
    const slug = match[2].trim();
    const coding = toNumber(match[3]);
    if (!name || !slug || coding == null) continue;
    items.push({ name, slug, coding });
  }
  return items;
}

export async function fetchBenchlm({
  fetchImpl = globalThis.fetch,
  now = DEFAULT_NOW,
} = {}) {
  const fetchedAt = now().toISOString();
  const warnings = [];
  let apiItems = [];
  try {
    const apiRes = await fetchImpl(BENCHLM_API_URL, { headers: { accept: "application/json" } });
    if (!apiRes?.ok) {
      const message = `BenchLM API request failed: HTTP ${apiRes?.status ?? "unknown"}`;
      return {
        status: "error",
        fetchedAt,
        items: [],
        warnings: [message],
        error: message,
        attribution: BENCHLM_ATTRIBUTION,
      };
    }
    const payload = await apiRes.json();
    if (!payload || !Array.isArray(payload.models)) {
      const message = "BenchLM API returned an unparseable payload";
      return {
        status: "error",
        fetchedAt,
        items: [],
        warnings: [message],
        error: message,
        attribution: BENCHLM_ATTRIBUTION,
      };
    }
    apiItems = parseBenchlmLeaderboard(payload);
  } catch (error) {
    const message = `BenchLM API fetch failed: ${error?.message ?? error}`;
    return {
      status: "error",
      fetchedAt,
      items: [],
      warnings: [message],
      error: message,
      attribution: BENCHLM_ATTRIBUTION,
    };
  }

  let markdownItems = [];
  try {
    const mdRes = await fetchImpl(BENCHLM_CODING_MD_URL, { headers: { accept: "text/markdown" } });
    if (!mdRes?.ok) {
      warnings.push(`BenchLM coding markdown request failed: HTTP ${mdRes?.status ?? "unknown"}`);
    } else {
      markdownItems = parseBenchlmCodingMarkdown(await mdRes.text());
    }
  } catch (error) {
    warnings.push(`BenchLM coding markdown fetch failed: ${error?.message ?? error}`);
  }

  const items = apiItems.map((item) => ({ ...item }));
  const seen = new Set(items.map((item) => normaliseModelSlug(item.slug)).filter(Boolean));
  for (const mdItem of markdownItems) {
    const key = normaliseModelSlug(mdItem.slug);
    if (!key || seen.has(key)) continue;
    seen.add(key);
    items.push({
      name: mdItem.name,
      slug: key,
      coding: mdItem.coding,
      agentic: null,
      reasoning: null,
      overall: null,
      evidenceStatus: null,
    });
  }

  return {
    status: "ok",
    fetchedAt,
    items,
    warnings,
    attribution: BENCHLM_ATTRIBUTION,
  };
}
