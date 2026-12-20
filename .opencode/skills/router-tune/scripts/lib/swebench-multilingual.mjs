export const SWEBENCH_MULTILINGUAL_URL = "https://llm-stats.com/benchmarks/swe-bench-multilingual";

const DEFAULT_NOW = () => new Date();

function decodeEntities(text) {
  return String(text ?? "")
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&quot;/gi, "\"")
    .replace(/&#39;/gi, "'")
    .replace(/&#x27;/gi, "'")
    .replace(/&#x([0-9a-f]+);/gi, (_, hex) => String.fromCodePoint(parseInt(hex, 16)))
    .replace(/&#(\d+);/g, (_, dec) => String.fromCodePoint(Number(dec)));
}

function cleanText(html) {
  return decodeEntities(String(html ?? "").replace(/<[^>]*>/g, " "))
    .replace(/\s+/g, " ")
    .trim();
}

function toScore(text) {
  const parsed = Number(String(text ?? "").trim());
  return Number.isFinite(parsed) ? parsed : null;
}

export function parseSwebenchMultilingualHtml(html) {
  const text = String(html ?? "");
  const items = [];
  const seen = new Set();
  const rowPattern = /<tr\b[^>]*>([\s\S]*?)<\/tr>/gi;
  for (const rowMatch of text.matchAll(rowPattern)) {
    const row = rowMatch[1];
    if (!row.includes('href="/models/')) continue;
    const linkMatch = row.match(/<a\b[^>]*href=["']\/models\/([^"']+)["'][^>]*>([\s\S]*?)<\/a>/i);
    if (!linkMatch) continue;
    const slug = linkMatch[1].trim();
    const name = cleanText(linkMatch[2]);
    if (!slug || !name) continue;
    const scoreMatch = row.match(/<button\b[^>]*>\s*([0-9]*\.?[0-9]+)\s*<\/button>/i);
    if (!scoreMatch) continue;
    const score = toScore(scoreMatch[1]);
    if (score == null) continue;
    if (seen.has(slug)) continue;
    seen.add(slug);
    items.push({ slug, name, score });
  }
  return items;
}

export async function fetchSwebenchMultilingual({
  fetchImpl = globalThis.fetch,
  now = DEFAULT_NOW,
} = {}) {
  const fetchedAt = now().toISOString();
  try {
    const res = await fetchImpl(SWEBENCH_MULTILINGUAL_URL, { headers: { accept: "text/html" } });
    if (!res?.ok) {
      return {
        status: "error",
        fetchedAt,
        items: [],
        error: `SWE-bench Multilingual request failed: HTTP ${res?.status ?? "unknown"}`,
      };
    }
    const html = await res.text();
    const items = parseSwebenchMultilingualHtml(html);
    if (items.length === 0) {
      return {
        status: "error",
        fetchedAt,
        items: [],
        error: "SWE-bench Multilingual page contained no parsable rows",
      };
    }
    return { status: "ok", fetchedAt, items };
  } catch (error) {
    return {
      status: "error",
      fetchedAt,
      items: [],
      error: `SWE-bench Multilingual fetch failed: ${error?.message ?? error}`,
    };
  }
}
