export const LMARENA_ROWS_URL = "https://datasets-server.huggingface.co/rows";
export const LMARENA_CONFIGS = ["webdev"];

export const DEFAULT_LMARENA_CATEGORIES = {
  webdev: [],
};

const PAGE_SIZE = 100;
const MAX_PAGES = 500;
const DEFAULT_PAGE_DELAY_MS = 1500;
const DEFAULT_MAX_RETRIES = 6;
const DEFAULT_RETRY_BASE_MS = 2000;
const DEFAULT_MAX_RETRY_DELAY_MS = 60000;

const defaultSleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

export function parseArenaRows(rows, category = "overall") {
  return (Array.isArray(rows) ? rows : [])
    .filter((row) => row && row.category === category)
    .map((row) => ({
      modelName: String(row.model_name ?? ""),
      organization: row.organization ?? null,
      rating: row.rating ?? row.score ?? null,
      rank: typeof row.rank === "number" ? row.rank : null,
      category: row.category,
      publishDate: row.leaderboard_publish_date ?? null,
    }));
}

function rowsUrl(config, offset, category = "overall") {
  const params = new URLSearchParams({
    dataset: "lmarena-ai/leaderboard-dataset",
    config,
    split: "latest",
    where: `"category"='${category}'`,
    offset: String(offset),
    length: String(PAGE_SIZE),
  });
  return `${LMARENA_ROWS_URL}?${params.toString()}`;
}

function isRetryableStatus(status) {
  return status === 429 || status === 408 || (status >= 500 && status <= 599);
}

function retryAfterHeader(res) {
  const headers = res?.headers;
  if (!headers) return null;
  if (typeof headers.get === "function") return headers.get("retry-after");
  const key = Object.keys(headers).find((name) => name.toLowerCase() === "retry-after");
  return key ? headers[key] : null;
}

function parseRetryAfterMs(value, nowMs) {
  if (value == null) return null;
  const text = String(value).trim();
  if (!text) return null;
  if (/^\d+(?:\.\d+)?$/.test(text)) return Math.max(0, Number(text) * 1000);
  const date = Date.parse(text);
  if (!Number.isFinite(date)) return null;
  return Math.max(0, date - nowMs);
}

function backoffMs(retryNumber, retryBaseMs, maxRetryDelayMs) {
  return Math.min(maxRetryDelayMs, retryBaseMs * 2 ** (retryNumber - 1));
}

async function fetchWithRetry(url, {
  fetchImpl,
  headers,
  offset,
  maxRetries,
  retryBaseMs,
  maxRetryDelayMs,
  sleepImpl,
  now,
}) {
  for (let attempt = 0; attempt <= maxRetries; attempt += 1) {
    let res;
    try {
      res = await fetchImpl(url, { headers });
    } catch (error) {
      if (attempt >= maxRetries) {
        throw new Error(`network error at offset ${offset} after ${attempt + 1} attempts: ${error?.message ?? error}`);
      }
      await sleepImpl(backoffMs(attempt + 1, retryBaseMs, maxRetryDelayMs));
      continue;
    }
    if (res.ok) return res;
    const status = res.status;
    if (isRetryableStatus(status)) {
      if (attempt >= maxRetries) {
        throw new Error(`HTTP ${status} at offset ${offset} after ${attempt + 1} attempts`);
      }
      const nowDate = typeof now === "function" ? now() : now;
      const nowMs = nowDate instanceof Date ? nowDate.getTime() : new Date(nowDate ?? Date.now()).getTime();
      const retryAfter = parseRetryAfterMs(retryAfterHeader(res), nowMs);
      const delay = retryAfter != null
        ? Math.min(maxRetryDelayMs, retryAfter)
        : backoffMs(attempt + 1, retryBaseMs, maxRetryDelayMs);
      await sleepImpl(delay);
      continue;
    }
    throw new Error(`HTTP ${status} at offset ${offset}`);
  }
  throw new Error(`HTTP request failed at offset ${offset}`);
}

async function fetchCategoryRows(config, category, {
  fetchImpl,
  headers,
  sleepImpl,
  pageDelayMs,
  maxRetries,
  retryBaseMs,
  maxRetryDelayMs,
  now,
  pace,
}) {
  const rawRows = [];
  for (let page = 0, offset = 0; page < MAX_PAGES; page += 1, offset += PAGE_SIZE) {
    await pace();
    const res = await fetchWithRetry(rowsUrl(config, offset, category), {
      fetchImpl,
      headers,
      offset,
      maxRetries,
      retryBaseMs,
      maxRetryDelayMs,
      sleepImpl,
      now,
    });
    const payload = await res.json();
    const rows = Array.isArray(payload?.rows) ? payload.rows : [];
    for (const entry of rows) {
      if (entry && entry.row) rawRows.push(entry.row);
    }
    if (rows.length < PAGE_SIZE) break;
  }
  return rawRows;
}

function dedupeRows(rows) {
  const seen = new Map();
  for (const row of rows) seen.set(`${row.modelName}|${row.category}`, row);
  return [...seen.values()];
}

async function fetchConfig(config, {
  fetchImpl,
  hfToken,
  sleepImpl,
  pageDelayMs,
  maxRetries,
  retryBaseMs,
  maxRetryDelayMs,
  now,
}) {
  const headers = { accept: "application/json" };
  if (hfToken) headers.authorization = `Bearer ${hfToken}`;
  let requestCount = 0;
  const pace = async () => {
    if (requestCount > 0 && pageDelayMs > 0) await sleepImpl(pageDelayMs);
    requestCount += 1;
  };
  const options = {
    fetchImpl,
    headers,
    sleepImpl,
    pageDelayMs,
    maxRetries,
    retryBaseMs,
    maxRetryDelayMs,
    now,
    pace,
  };

  const overallRows = await fetchCategoryRows(config, "overall", options);
  const items = dedupeRows(parseArenaRows(overallRows, "overall"));

  const publishDate = items[0]?.publishDate
    ?? overallRows.find((r) => r?.leaderboard_publish_date)?.leaderboard_publish_date
    ?? null;
  return { status: "ok", publishDate, items };
}

export async function fetchLmArena({
  fetchImpl = globalThis.fetch,
  configs = LMARENA_CONFIGS,
  hfToken = process.env.HF_TOKEN,
  now = () => new Date(),
  sleepImpl = defaultSleep,
  pageDelayMs = DEFAULT_PAGE_DELAY_MS,
  maxRetries = DEFAULT_MAX_RETRIES,
  retryBaseMs = DEFAULT_RETRY_BASE_MS,
  maxRetryDelayMs = DEFAULT_MAX_RETRY_DELAY_MS,
} = {}) {
  const results = {};
  const warnings = [];
  let okCount = 0;
  for (const config of configs) {
    try {
      results[config] = await fetchConfig(config, {
        fetchImpl,
        hfToken,
        sleepImpl,
        pageDelayMs,
        maxRetries,
        retryBaseMs,
        maxRetryDelayMs,
        now,
      });
      okCount += 1;
    } catch (error) {
      const message = `LMArena ${config} failed: ${error?.message ?? error}`;
      results[config] = { status: "error", publishDate: null, items: [], error: message };
      warnings.push(message);
    }
  }
  const status = okCount === 0 ? "error" : okCount === configs.length ? "ok" : "partial";
  return { status, fetchedAt: now().toISOString(), configs: results, warnings };
}
