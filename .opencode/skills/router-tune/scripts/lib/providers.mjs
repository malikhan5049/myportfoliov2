import { execFile as nodeExecFile } from "node:child_process";
import { blendUsd, catalogSha256, isAccessibleModel, normalizeItems, resolveConfigId } from "./catalog.mjs";

const COPILOT_PROVIDER = "github-copilot";
const COPILOT_PREFIX = `${COPILOT_PROVIDER}/`;
const DEFAULT_PROBE_TIMEOUT_MS = 15000;
const MAX_BUFFER_BYTES = 4 * 1024 * 1024;
const ANSI_PATTERN = /\u001B\[[0-9;]*m/g;

const MODALITY_ALIASES = new Map([
  ["image", "image/png"],
  ["pdf", "application/pdf"],
]);

export const PROVIDERS = Object.freeze({
  "opencode-go": Object.freeze({
    id: "opencode-go",
    label: "OpenCode Go",
    kind: "opencode",
    url: "https://opencode.ai/inference/go/v1/models",
    costPolicy: "go-monthly",
    monthlyAllowance: true,
    requiresPrices: true,
    requiresAvailabilityProbe: false,
  }),
  "opencode": Object.freeze({
    id: "opencode",
    label: "OpenCode",
    kind: "opencode",
    url: "https://opencode.ai/inference/v1/models",
    costPolicy: "go-monthly",
    monthlyAllowance: false,
    requiresPrices: false,
    requiresAvailabilityProbe: false,
  }),
  "github-copilot": Object.freeze({
    id: "github-copilot",
    label: "GitHub Copilot",
    kind: "models-dev",
    providerKey: COPILOT_PROVIDER,
    url: "https://models.dev/api.json",
    costPolicy: "blend-proxy",
    monthlyAllowance: false,
    requiresPrices: true,
    requiresAvailabilityProbe: true,
  }),
});

export const PROVIDER_IDS = Object.freeze(Object.keys(PROVIDERS));

export function getProvider(id) {
  if (typeof id !== "string" || !Object.prototype.hasOwnProperty.call(PROVIDERS, id)) {
    throw new Error(`unknown provider: ${id}`);
  }
  return PROVIDERS[id];
}

function isFiniteNumber(value) {
  return typeof value === "number" && Number.isFinite(value);
}

function fetchedAtOf(now) {
  const value = typeof now === "function" ? now() : (now ?? new Date());
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) throw new Error(`invalid catalog clock value: ${value}`);
  return date.toISOString();
}

function runExecFile(execFileImpl, file, args, options) {
  return new Promise((resolve, reject) => {
    let settled = false;
    const finish = (error, value) => {
      if (settled) return;
      settled = true;
      if (error) {
        reject(error);
        return;
      }
      if (typeof value === "string") {
        resolve({ stdout: value, stderr: "" });
        return;
      }
      resolve({
        stdout: String(value?.stdout ?? ""),
        stderr: String(value?.stderr ?? ""),
      });
    };

    let result;
    try {
      result = execFileImpl(file, args, options, (error, stdout, stderr) => {
        finish(error, { stdout, stderr });
      });
    } catch (error) {
      finish(error);
      return;
    }
    if (result && typeof result.then === "function") {
      result.then(
        (value) => finish(null, value),
        (error) => finish(error),
      );
    }
  });
}

export function parseOpenCodeModelsOutput(stdout) {
  if (typeof stdout !== "string") {
    throw new Error("malformed `opencode models` output: expected text");
  }
  const lines = stdout
    .split(/\r?\n/)
    .map((line) => line.replace(ANSI_PATTERN, "").trim())
    .filter(Boolean);
  if (lines.length === 0) {
    throw new Error("malformed `opencode models` output: empty output");
  }

  const ids = [];
  for (const line of lines) {
    const slash = line.indexOf("/");
    if (slash <= 0 || slash === line.length - 1 || /\s/.test(line)) {
      throw new Error(`malformed \`opencode models\` output: unexpected line "${line}"`);
    }
    const provider = line.slice(0, slash);
    const id = line.slice(slash + 1);
    if (provider !== COPILOT_PROVIDER) continue;
    if (id.toLowerCase() === "auto") continue;
    ids.push(id);
  }

  const unique = [...new Set(ids)];
  if (unique.length === 0) {
    throw new Error(`no selectable ${COPILOT_PROVIDER} models found in \`opencode models\` output`);
  }
  return unique;
}

export async function probeOpenCodeCopilotModels({ execFileImpl, timeoutMs } = {}) {
  const impl = execFileImpl ?? nodeExecFile;
  if (typeof impl !== "function") throw new Error("execFileImpl must be a function");
  const timeout = isFiniteNumber(timeoutMs) && timeoutMs > 0 ? timeoutMs : DEFAULT_PROBE_TIMEOUT_MS;
  const options = {
    timeout,
    maxBuffer: MAX_BUFFER_BYTES,
    encoding: "utf8",
    windowsHide: true,
    shell: process.platform === "win32",
  };

  let result;
  try {
    result = await runExecFile(impl, "opencode", ["models"], options);
  } catch (error) {
    const timedOut = error?.code === "ETIMEDOUT"
      || (error?.killed === true && (error?.signal === "SIGTERM" || error?.signal === "SIGKILL"));
    if (timedOut) throw new Error(`opencode models timed out after ${timeout}ms`);
    const stderr = typeof error?.stderr === "string" ? error.stderr.trim() : "";
    const detail = stderr || error?.message || String(error);
    throw new Error(`opencode models failed: ${detail}`);
  }
  return parseOpenCodeModelsOutput(result.stdout);
}

function toAvailableSet(availableIds) {
  if (availableIds == null
    || typeof availableIds === "string"
    || typeof availableIds[Symbol.iterator] !== "function") {
    throw new Error("normalizeModelsDevCopilotCatalog requires availableIds from `opencode models`");
  }
  const ids = new Set();
  for (const raw of availableIds) {
    if (typeof raw !== "string") continue;
    let id = raw.trim();
    if (id.startsWith(COPILOT_PREFIX)) id = id.slice(COPILOT_PREFIX.length);
    if (!id) continue;
    if (id.toLowerCase() === "auto") continue;
    ids.add(id);
  }
  return ids;
}

function inputModalitiesOf(item) {
  const raw = item.modalities?.input;
  if (!Array.isArray(raw)) return ["text"];
  return raw.map((value) => MODALITY_ALIASES.get(value) ?? value);
}

function outputModalitiesOf(item) {
  const raw = item.modalities?.output;
  return Array.isArray(raw) ? raw : [];
}

export function normalizeModelsDevCopilotCatalog(payload, { availableIds, now } = {}) {
  const providerBlock = payload && typeof payload === "object" ? payload[COPILOT_PROVIDER] : null;
  const rawModels = providerBlock?.models;
  if (!rawModels || typeof rawModels !== "object" || Array.isArray(rawModels)) {
    throw new Error("models.dev payload is missing github-copilot.models");
  }
  const entries = Object.entries(rawModels);
  if (entries.length === 0) {
    throw new Error("models.dev github-copilot.models is empty");
  }
  const available = toAvailableSet(availableIds);
  const fetchedAt = fetchedAtOf(now);
  const models = [];

  for (const [key, item] of entries) {
    if (!item || typeof item !== "object" || Array.isArray(item)) continue;
    const id = typeof item.id === "string" && item.id.trim() ? item.id.trim() : key;
    if (!id || id.toLowerCase() === "auto") continue;
    if (!available.has(id)) continue;

    const inUsd = isFiniteNumber(item.cost?.input) ? item.cost.input : null;
    const outUsd = isFiniteNumber(item.cost?.output) ? item.cost.output : null;
    const hasKnownCost = inUsd !== null && outUsd !== null;
    const model = {
      provider: COPILOT_PROVIDER,
      id,
      configId: resolveConfigId(COPILOT_PROVIDER, id),
      name: typeof item.name === "string" && item.name ? item.name : id,
      context: isFiniteNumber(item.limit?.context) ? item.limit.context : 0,
      tools: item.tool_call === true,
      reasoning: item.reasoning === true,
      modalities: inputModalitiesOf(item),
      outputModalities: outputModalitiesOf(item),
      reasoningEffort: null,
      structuredOutput: typeof item.structured_output === "boolean" ? item.structured_output : null,
      openWeights: typeof item.open_weights === "boolean" ? item.open_weights : null,
      knowledge: item.knowledge ?? null,
      family: item.family ?? null,
      inUsd,
      outUsd,
      monthlyUsage: null,
      training: false,
      trainingKnown: false,
      zdr: null,
      limitedRegions: false,
      releaseDate: item.release_date ?? null,
      deprecated: item.deprecated === true || item.status === "deprecated" || item.status === "retired",
    };
    models.push({ ...model, blendUsd: hasKnownCost ? blendUsd(model) : null });
  }

  if (models.length === 0) {
    throw new Error("models.dev github-copilot catalog has no models available in local `opencode models` output");
  }
  const catalog = { fetchedAt, models };
  return { ...catalog, sha256: catalogSha256(catalog) };
}

async function fetchJson(fetchImpl, providerId, url) {
  const res = await fetchImpl(url, { headers: { accept: "application/json" } });
  if (!res?.ok) {
    throw new Error(`catalog fetch failed for ${providerId}: HTTP ${res?.status}`);
  }
  return res.json();
}

export async function fetchProviderCatalog(providerId, deps = {}) {
  const provider = getProvider(providerId);
  const fetchImpl = deps.fetchImpl ?? globalThis.fetch;
  if (typeof fetchImpl !== "function") throw new Error("fetch implementation unavailable");
  const now = deps.now ?? (() => new Date());

  if (provider.kind === "models-dev") {
    const payload = await fetchJson(fetchImpl, provider.id, provider.url);
    const availableIds = await probeOpenCodeCopilotModels({
      execFileImpl: deps.execFileImpl,
      timeoutMs: deps.timeoutMs,
    });
    const normalized = normalizeModelsDevCopilotCatalog(payload, { availableIds, now });
    const models = normalized.models.filter(isAccessibleModel);
    if (models.length === 0) {
      throw new Error(`${provider.id} catalog has no selectable models with known cost`);
    }
    const catalog = { fetchedAt: normalized.fetchedAt, models };
    return { ...catalog, sha256: catalogSha256(catalog) };
  }

  if (provider.kind === "opencode") {
    const payload = await fetchJson(fetchImpl, provider.id, provider.url);
    const models = normalizeItems(provider.id, payload).filter(isAccessibleModel);
    if (models.length === 0) {
      throw new Error(`catalog returned no selectable models for ${provider.id}`);
    }
    if (provider.requiresPrices && !models.some((m) => m.inUsd > 0 || m.outUsd > 0)) {
      throw new Error("catalog returned no prices; refusing to treat every model as free");
    }
    const catalog = { fetchedAt: fetchedAtOf(now), models };
    return { ...catalog, sha256: catalogSha256(catalog) };
  }

  throw new Error(`provider ${providerId} has no catalog adapter`);
}
