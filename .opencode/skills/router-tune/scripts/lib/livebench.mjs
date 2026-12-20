export const LIVEBENCH_RELEASES = ["20261014", "20261025", "20261106"];
export const LIVEBENCH_HOME_URL = "https://livebench.ai/";
export const LIVEBENCH_FALLBACK_RELEASE_DATE = "20261106";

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
  const text = String(value).trim();
  if (!text) return null;
  const parsed = Number(text);
  return Number.isFinite(parsed) ? parsed : null;
}

function splitCsvLine(line) {
  const fields = [];
  let current = "";
  let inQuotes = false;
  for (let i = 0; i < line.length; i += 1) {
    const ch = line[i];
    if (inQuotes) {
      if (ch === "\"") {
        if (line[i + 1] === "\"") {
          current += "\"";
          i += 1;
        } else {
          inQuotes = false;
        }
      } else {
        current += ch;
      }
    } else if (ch === "\"") {
      inQuotes = true;
    } else if (ch === ",") {
      fields.push(current);
      current = "";
    } else {
      current += ch;
    }
  }
  fields.push(current);
  return fields;
}

function normaliseHeader(name) {
  return String(name ?? "").replace(/^\uFEFF/, "").trim().toLowerCase();
}

export function parseLivebenchCsv(csvText) {
  const lines = String(csvText ?? "").split(/\r?\n/);
  let headerIndex = -1;
  for (let i = 0; i < lines.length; i += 1) {
    if (lines[i].trim()) {
      headerIndex = i;
      break;
    }
  }
  if (headerIndex < 0) return [];
  const header = splitCsvLine(lines[headerIndex]).map(normaliseHeader);
  const column = (name) => header.indexOf(name);
  const modelIdx = column("model");
  if (modelIdx < 0) return [];

  const metricColumns = [
    ["longAgentic", "long_agentic"],
    ["reasoning", "reasoning"],
    ["coding", "coding"],
    ["browser", "browser"],
    ["dataAnalysis", "data_analysis"],
    ["research", "research"],
    ["design", "design"],
  ];

  const items = [];
  for (let i = headerIndex + 1; i < lines.length; i += 1) {
    const raw = lines[i];
    if (!raw.trim()) continue;
    const fields = splitCsvLine(raw);
    if (fields.length < header.length) continue;
    const model = String(fields[modelIdx] ?? "").trim();
    if (!model) continue;
    const hasMetricValue = metricColumns.some(([, headerName]) => {
      const idx = column(headerName);
      return idx >= 0 && String(fields[idx] ?? "").trim() !== "";
    });
    if (!hasMetricValue) continue;
    const item = { slug: normaliseModelSlug(model) };
    if (!item.slug) continue;
    for (const [key, headerName] of metricColumns) {
      const idx = column(headerName);
      item[key] = idx >= 0 ? toNumber(fields[idx]) : null;
    }
    items.push(item);
  }
  return items;
}

function extractReleaseDates(text) {
  return [...String(text ?? "").matchAll(/\b(20\d{6})\b/g)].map((match) => match[1]);
}

export async function discoverLivebenchReleaseDate({
  fetchImpl = globalThis.fetch,
} = {}) {
  try {
    const homeRes = await fetchImpl(LIVEBENCH_HOME_URL, { headers: { accept: "text/html" } });
    if (!homeRes?.ok) return LIVEBENCH_FALLBACK_RELEASE_DATE;
    const html = await homeRes.text();
    const match = String(html ?? "").match(/src=["']([^"']*static\/js\/main[^"']*\.js)["']/i);
    if (!match) return LIVEBENCH_FALLBACK_RELEASE_DATE;
    const src = match[1];
    const scriptUrl = new URL(src, LIVEBENCH_HOME_URL).toString();
    const scriptRes = await fetchImpl(scriptUrl, { headers: { accept: "application/javascript" } });
    if (!scriptRes?.ok) return LIVEBENCH_FALLBACK_RELEASE_DATE;
    const script = await scriptRes.text();
    const dates = extractReleaseDates(script);
    if (dates.length === 0) return LIVEBENCH_FALLBACK_RELEASE_DATE;
    return dates.reduce((max, date) => (date > max ? date : max));
  } catch {
    return LIVEBENCH_FALLBACK_RELEASE_DATE;
  }
}

export function livebenchCsvUrl(releaseDate) {
  return `https://livebench.ai/data/${releaseDate}/table.csv`;
}

export async function fetchLivebench({
  fetchImpl = globalThis.fetch,
  now = DEFAULT_NOW,
  releaseDate: releaseDateOverride = null,
} = {}) {
  const fetchedAt = now().toISOString();
  const releaseDate = releaseDateOverride ?? await discoverLivebenchReleaseDate({ fetchImpl });
  try {
    const res = await fetchImpl(livebenchCsvUrl(releaseDate), { headers: { accept: "text/csv" } });
    if (!res?.ok) {
      return {
        status: "error",
        releaseDate,
        fetchedAt,
        items: [],
        error: `LiveBench CSV request failed: HTTP ${res?.status ?? "unknown"}`,
      };
    }
    const csvText = await res.text();
    const items = parseLivebenchCsv(csvText);
    if (items.length === 0) {
      return {
        status: "error",
        releaseDate,
        fetchedAt,
        items: [],
        error: "LiveBench CSV contained no valid rows",
      };
    }
    return { status: "ok", releaseDate, fetchedAt, items };
  } catch (error) {
    return {
      status: "error",
      releaseDate,
      fetchedAt,
      items: [],
      error: `LiveBench fetch failed: ${error?.message ?? error}`,
    };
  }
}
