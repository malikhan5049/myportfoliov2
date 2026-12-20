export const CAPABILITY_DIMENSIONS = ["general", "reasoning", "backend", "frontend", "multimodal", "agentic"];

const isFiniteNumber = (value) => typeof value === "number" && Number.isFinite(value);
const isPositiveNumber = (value) => isFiniteNumber(value) && value > 0;

function blendOf(model) {
  if (isFiniteNumber(model.blendUsd)) return model.blendUsd;
  if (isFiniteNumber(model.inUsd) && isFiniteNumber(model.outUsd)) {
    return Math.round((0.25 * model.inUsd + 0.75 * model.outUsd) * 1e6) / 1e6;
  }
  return null;
}

function booleanOrNull(value) {
  return typeof value === "boolean" ? value : null;
}

function buildFacts(model) {
  return {
    context: isFiniteNumber(model.context) ? model.context : null,
    tools: booleanOrNull(model.tools),
    reasoning: booleanOrNull(model.reasoning),
    reasoningEffort: Array.isArray(model.reasoningEffort) ? model.reasoningEffort : null,
    structuredOutput: booleanOrNull(model.structuredOutput),
    modalities: {
      input: Array.isArray(model.modalities) ? model.modalities : [],
      output: Array.isArray(model.outputModalities) ? model.outputModalities : [],
    },
    openWeights: booleanOrNull(model.openWeights),
    knowledge: model.knowledge ?? null,
    family: model.family ?? null,
    training: booleanOrNull(model.training),
    trainingKnown: booleanOrNull(model.trainingKnown),
    zdr: model.zdr ?? null,
    limitedRegions: booleanOrNull(model.limitedRegions),
    releaseDate: model.releaseDate ?? null,
    price: {
      inUsd: isFiniteNumber(model.inUsd) ? model.inUsd : null,
      outUsd: isFiniteNumber(model.outUsd) ? model.outUsd : null,
      blendUsd: blendOf(model),
    },
  };
}

function meanOf(values) {
  const finite = values.filter(isFiniteNumber);
  if (finite.length === 0) return null;
  return finite.reduce((sum, value) => sum + value, 0) / finite.length;
}

function livebenchCompositeOf(item) {
  return meanOf([item?.coding, item?.design, item?.longAgentic, item?.reasoning]);
}

function benchlmCompositeOf(item) {
  return meanOf([item?.coding, item?.agentic, item?.reasoning]);
}

function scoreCandidates(id, maps, dates) {
  const webdev = maps.lmarenaWebdevById.get(id);
  const livebench = maps.livebenchById.get(id);
  const benchlm = maps.benchlmById.get(id);
  const swebench = maps.swebenchById.get(id);

  const candidate = (value, scale, source, metric, date) => (isPositiveNumber(value)
    ? { value, scale, source, metric, date: date ?? null }
    : null);

  const livebenchMetric = (value, metric) => candidate(
    value, "livebench-score", "livebench", metric, dates.livebench,
  );
  const benchlmMetric = (value, metric) => candidate(
    value, "benchlm-score", "benchlm", metric, dates.benchlm,
  );
  const webdevMetric = candidate(
    webdev?.rating, "lmarena-rating", "lmarena", "webdev.overall", dates.lmarenaWebdev,
  );

  return {
    general: livebenchMetric(livebenchCompositeOf(livebench), "composite")
      ?? benchlmMetric(benchlmCompositeOf(benchlm), "composite"),
    reasoning: livebenchMetric(livebench?.reasoning, "reasoning")
      ?? benchlmMetric(benchlm?.reasoning, "reasoning"),
    backend: candidate(swebench?.score, "swebench-resolve", "swebench-multilingual", "resolve", dates.swebenchMultilingual)
      ?? livebenchMetric(livebench?.coding, "coding")
      ?? benchlmMetric(benchlm?.coding, "coding")
      ?? webdevMetric,
    frontend: webdevMetric,
    multimodal: null,
    agentic: livebenchMetric(livebench?.longAgentic, "long_agentic")
      ?? benchlmMetric(benchlm?.agentic, "agentic"),
  };
}

function metricKey(candidate) {
  return `${candidate.source}|${candidate.metric}`;
}

function percentileFor(value, population) {
  const values = population ? [...population.values()] : [];
  if (values.length === 0) return 50;
  const count = values.filter((entry) => entry <= value).length;
  return Math.round((100 * count) / values.length);
}

export function buildCapabilities({
  models = [],
  lmarenaWebdevById = new Map(),
  livebenchById = new Map(),
  benchlmById = new Map(),
  swebenchById = new Map(),
  dates = {},
} = {}) {
  const maps = { lmarenaWebdevById, livebenchById, benchlmById, swebenchById };
  const resolvedDates = {
    lmarenaWebdev: dates?.lmarenaWebdev ?? null,
    livebench: dates?.livebench ?? null,
    benchlm: dates?.benchlm ?? null,
    swebenchMultilingual: dates?.swebenchMultilingual ?? null,
  };
  const rawByModel = new Map();
  const populations = new Map();

  for (const model of models) {
    if (!model || typeof model.id !== "string" || !model.id) continue;
    const candidates = scoreCandidates(model.id, maps, resolvedDates);
    rawByModel.set(model.id, candidates);
    for (const dim of CAPABILITY_DIMENSIONS) {
      const candidate = candidates[dim];
      if (!candidate) continue;
      const key = metricKey(candidate);
      if (!populations.has(key)) populations.set(key, new Map());
      const byModel = populations.get(key);
      if (!byModel.has(model.id)) byModel.set(model.id, candidate.value);
    }
  }

  const capabilities = {};
  for (const model of models) {
    if (!model || typeof model.id !== "string" || !model.id) continue;
    const candidates = rawByModel.get(model.id) ?? {};
    const scores = {};
    for (const dim of CAPABILITY_DIMENSIONS) {
      const candidate = candidates[dim];
      if (!candidate) {
        scores[dim] = null;
        continue;
      }
      scores[dim] = {
        value: candidate.value,
        scale: candidate.scale,
        percentile: percentileFor(candidate.value, populations.get(metricKey(candidate))),
        source: candidate.source,
        metric: candidate.metric,
        date: candidate.date ?? null,
        confidence: "measured",
      };
    }
    capabilities[model.id] = {
      id: model.id,
      name: model.name ?? model.id,
      provider: model.provider ?? null,
      facts: buildFacts(model),
      scores,
    };
  }
  return capabilities;
}

export function capabilityCoverage(capabilities = {}) {
  const entries = Object.values(capabilities ?? {});
  const measured = {};
  const unknown = {};
  for (const dim of CAPABILITY_DIMENSIONS) {
    measured[dim] = entries.filter((entry) => entry?.scores?.[dim] != null).length;
    unknown[dim] = entries.length - measured[dim];
  }
  return { total: entries.length, measured, unknown };
}
