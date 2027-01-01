/**
 * Snapshot builder for the router-tune model ranking.
 *
 * Measured sources are:
 *   - LMArena webdev config
 *   - LiveBench (agentic/coding composite)
 *   - BenchLM (coding/agentic/reasoning composite)
 *   - SWE-bench Multilingual
 * LiveBench and BenchLM share one rank family (`livebench-benchlm`); LiveBench
 * wins when both have a composite for a catalog id.
 *
 * Capability data API (exported by buildCapabilityInputs and passed to
 * capabilities.mjs's buildCapabilities):
 *   {
 *     models,
 *     lmarenaWebdevById: Map<id, lmarenaItem>,
 *     livebenchById: Map<id, livebenchItem>,
 *     benchlmById: Map<id, benchlmItem>,
 *     swebenchById: Map<id, swebenchItem>,
 *     dates: {
 *       lmarenaWebdev: "YYYY-MM-DD" | null,
 *       livebench: "YYYY-MM-DD" | null,
 *       benchlm: "YYYY-MM-DD" | null,
 *       swebenchMultilingual: "YYYY-MM-DD" | null,
 *     },
 *   }
 * Each item is the deterministic variant selected for that catalog id while
 * matching the source payload.
 */
import { buildCapabilities } from './capabilities.mjs';
import { isAccessibleModel } from './catalog.mjs';

const FLAGS = ['ui', 'general', 'backend'];
const clamp = (value, lo, hi) => Math.min(hi, Math.max(lo, value));
const isPositiveNumber = value => typeof value === 'number' && Number.isFinite(value) && value > 0;
const isFiniteNumber = value => typeof value === 'number' && Number.isFinite(value);
const isOkStatus = status => status === 'ok' || status === 'partial';

export function normaliseId(text) {
  return String(text ?? '')
    .toLowerCase()
    .split('/')
    .pop()
    .replace(/\([^)]*\)/g, ' ')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

function uniqueModels(models = [], catalogs = []) {
  const out = [];
  const seen = new Set();
  const add = model => {
    if (!model || typeof model.id !== 'string' || !model.id) return;
    if (typeof model.provider === 'string' && !isAccessibleModel(model)) return;
    if (seen.has(model.id)) return;
    seen.add(model.id);
    out.push(model);
  };
  for (const model of models ?? []) add(model);
  for (const catalog of catalogs ?? []) {
    for (const model of catalog?.models ?? []) add(model);
  }
  return out;
}

function stripVersionSuffix(key) {
  return key
    .replace(/-20\d{2}-\d{2}-\d{2}$/, '')
    .replace(/-20\d{6}$/, '')
    .replace(/-v\d+$/, '');
}

function addAlias(index, key, id) {
  if (!key) return;
  if (!index.has(key)) index.set(key, new Set());
  index.get(key).add(id);
}

function buildAliasIndex(models) {
  const exact = new Map();
  const stripped = new Map();
  const add = (text, id) => {
    const key = normaliseId(text);
    if (!key) return;
    addAlias(exact, key, id);
    addAlias(stripped, stripVersionSuffix(key), id);
  };
  for (const model of models) {
    add(model.id, model.id);
    if (model.name) add(model.name, model.id);
  }
  return { exact, stripped };
}

function resolveMatch(index, keys) {
  const collect = (map, transform) => {
    const ids = new Set();
    for (const key of keys) {
      const normalised = normaliseId(key);
      if (!normalised) continue;
      const lookup = transform(normalised);
      if (!lookup) continue;
      for (const id of map.get(lookup) ?? []) ids.add(id);
    }
    return ids;
  };
  let ids = collect(index.exact, key => key);
  if (ids.size === 0) ids = collect(index.stripped, stripVersionSuffix);
  if (ids.size === 0) return { status: 'none' };
  if (ids.size > 1) return { status: 'ambiguous', ids: [...ids].sort() };
  return { status: 'ok', id: [...ids][0] };
}

function compareNumbersDesc(a, b) {
  const aVal = isFiniteNumber(a) ? a : null;
  const bVal = isFiniteNumber(b) ? b : null;
  if (aVal == null && bVal == null) return 0;
  if (aVal == null) return 1;
  if (bVal == null) return -1;
  if (bVal !== aVal) return bVal - aVal;
  return 0;
}

function meanOf(values) {
  const finite = values.filter(isFiniteNumber);
  if (finite.length === 0) return null;
  return finite.reduce((sum, value) => sum + value, 0) / finite.length;
}

export function livebenchComposite(item) {
  return meanOf([item?.coding, item?.design, item?.longAgentic, item?.reasoning]);
}

export function benchlmComposite(item) {
  return meanOf([item?.coding, item?.agentic, item?.reasoning]);
}

function groupMatches(alias, items, keysOf, describe, label, warnings) {
  const groups = new Map();
  if (!Array.isArray(items)) return groups;
  for (const item of items) {
    if (!item || typeof item !== 'object') continue;
    const keys = keysOf(item).filter(key => key != null && key !== '');
    if (keys.length === 0) continue;
    const match = resolveMatch(alias, keys);
    if (match.status === 'none') continue;
    if (match.status === 'ambiguous') {
      warnings.push(`${label} record ${describe(item)} matches multiple catalog models (${match.ids.join(', ')}); skipped`);
      continue;
    }
    if (!groups.has(match.id)) groups.set(match.id, []);
    groups.get(match.id).push(item);
  }
  return groups;
}

function pickBest(items, scoreFn, tieBreakFn) {
  return [...items].sort((a, b) => {
    const scoreCompare = compareNumbersDesc(scoreFn(a), scoreFn(b));
    if (scoreCompare !== 0) return scoreCompare;
    return String(tieBreakFn(a) ?? '').localeCompare(String(tieBreakFn(b) ?? ''));
  })[0];
}

function matchLmarenaWebdev(alias, lmarena, warnings) {
  const selected = new Map();
  if (!lmarena || !isOkStatus(lmarena.status)) return selected;
  const entry = lmarena.configs?.webdev;
  if (!entry || entry.status !== 'ok' || !Array.isArray(entry.items)) return selected;
  const groups = groupMatches(
    alias,
    entry.items,
    item => [item.modelName],
    item => item.modelName ?? 'unknown',
    'LMArena webdev',
    warnings,
  );
  for (const [id, items] of groups) {
    const scored = items.filter(item => isFiniteNumber(item.rating));
    if (scored.length === 0) continue;
    selected.set(
      id,
      pickBest(
        scored,
        item => item.rating,
        item => item.modelName,
      ),
    );
  }
  return selected;
}

function matchLivebench(alias, livebench, warnings) {
  const selected = new Map();
  if (!livebench || !isOkStatus(livebench.status)) return selected;
  const groups = groupMatches(
    alias,
    livebench.items ?? [],
    item => [item.slug],
    item => item.slug ?? item.name ?? 'unknown',
    'LiveBench',
    warnings,
  );
  for (const [id, items] of groups) {
    selected.set(
      id,
      pickBest(items, livebenchComposite, item => item.slug ?? item.name),
    );
  }
  return selected;
}

function matchBenchlm(alias, benchlm, warnings) {
  const selected = new Map();
  if (!benchlm || !isOkStatus(benchlm.status)) return selected;
  const groups = groupMatches(
    alias,
    benchlm.items ?? [],
    item => [item.slug, item.name],
    item => item.slug ?? item.name ?? 'unknown',
    'BenchLM',
    warnings,
  );
  for (const [id, items] of groups) {
    selected.set(
      id,
      pickBest(items, benchlmComposite, item => item.slug ?? item.name),
    );
  }
  return selected;
}

function matchSwebench(alias, swebench, warnings) {
  const selected = new Map();
  if (!swebench || !isOkStatus(swebench.status)) return selected;
  const groups = groupMatches(
    alias,
    swebench.items ?? [],
    item => [item.slug, item.name],
    item => item.slug ?? item.name ?? 'unknown',
    'SWE-bench Multilingual',
    warnings,
  );
  for (const [id, items] of groups) {
    selected.set(
      id,
      pickBest(
        items,
        item => (isFiniteNumber(item.score) ? item.score : null),
        item => item.slug ?? item.name,
      ),
    );
  }
  return selected;
}

export function percentileMap(rawById) {
  const pairs = [];
  for (const [id, raw] of rawById ?? []) {
    if (isFiniteNumber(raw)) pairs.push({ id, raw });
  }
  pairs.sort((a, b) => b.raw - a.raw || a.id.localeCompare(b.id));
  const total = pairs.length;
  const normalized = new Map();
  pairs.forEach(({ id }, index) => {
    const position = index + 1;
    normalized.set(id, clamp(Math.round((99 * (total - position + 1)) / total), 1, 99));
  });
  return normalized;
}

function rawFieldMap(byId, field) {
  const map = new Map();
  for (const [id, item] of byId ?? []) {
    if (isFiniteNumber(item?.[field])) map.set(id, item[field]);
  }
  return map;
}

function topQuartile(byId) {
  const pairs = [];
  for (const [id, value] of byId) {
    if (isPositiveNumber(value)) pairs.push({ id, value });
  }
  if (pairs.length === 0) return null;
  pairs.sort((a, b) => b.value - a.value || a.id.localeCompare(b.id));
  const cutoff = Math.max(1, Math.ceil(pairs.length * 0.25));
  return new Set(pairs.slice(0, cutoff).map(entry => entry.id));
}

function carryFlag(id, flag, overlayById, bundledById, sources, notes) {
  const overlayRow = overlayById.get(id);
  if (overlayRow && (typeof overlayRow[flag] === 'boolean' || isFiniteNumber(overlayRow[flag]))) {
    if (!sources.includes('agent-overlay')) sources.push('agent-overlay');
    const value = typeof overlayRow[flag] === 'boolean' ? (overlayRow[flag] ? 1 : 0) : overlayRow[flag];
    notes.push(`${flag} carried from agent-overlay`);
    return value;
  }
  const bundledRow = bundledById.get(id);
  const bundledValue = bundledRow?.focusWeights?.[flag];
  if (isFiniteNumber(bundledValue)) {
    if (!sources.includes('bundled')) sources.push('bundled');
    notes.push(`${flag} carried from bundled`);
    return bundledValue;
  }
  return 0;
}

function resolveFlags({ id, flag, signals, overlayById, bundledById, sources, notes }) {
  if (flag === 'ui') {
    if (signals.lmarena.has(id)) {
      if (!sources.includes('lmarena')) sources.push('lmarena');
      return signals.top.lmarena?.has(id) ? 1 : 0;
    }
    return carryFlag(id, flag, overlayById, bundledById, sources, notes);
  }
  if (flag === 'backend') {
    if (signals.backend.has(id)) {
      for (const source of signals.backendSources.get(id) ?? []) {
        if (!sources.includes(source)) sources.push(source);
      }
      return signals.top.backend?.has(id) ? 1 : 0;
    }
    return carryFlag(id, flag, overlayById, bundledById, sources, notes);
  }
  if (flag === 'general') {
    if (signals.finalRank.has(id)) {
      return signals.top.general?.has(id) ? 1 : 0;
    }
    return carryFlag(id, flag, overlayById, bundledById, sources, notes);
  }
  return carryFlag(id, flag, overlayById, bundledById, sources, notes);
}

export function validateSnapshot(snapshot) {
  const fail = reason => {
    throw new Error(`invalid ranking snapshot: ${reason}`);
  };
  if (!snapshot || typeof snapshot !== 'object') fail('not an object');
  if (snapshot.version !== 2) fail('version must be 2');
  if (snapshot.catalogPath !== undefined || snapshot.catalogSha256 !== undefined) {
    fail('catalogPath/catalogSha256 are not part of ranking snapshot v2 (pin provider catalogs in plans)');
  }
  if (!Array.isArray(snapshot.rows)) fail('rows must be an array');
  const seen = new Set();
  for (const row of snapshot.rows) {
    if (!row || typeof row.id !== 'string' || !row.id) fail('row id must be a non-empty string');
    if (seen.has(row.id)) fail(`duplicate row id ${row.id}`);
    seen.add(row.id);
    if (!Number.isInteger(row.rank) || row.rank < 0 || row.rank > 99) fail(`rank must be an integer 0..99 for ${row.id}`);
    if (!row.focusWeights || typeof row.focusWeights !== 'object') fail(`focusWeights missing for ${row.id}`);
    for (const [name, value] of Object.entries(row.focusWeights)) {
      if (!isFiniteNumber(value)) fail(`focusWeights.${name} must be finite for ${row.id}`);
    }
  }
  if (!Array.isArray(snapshot.unranked) || snapshot.unranked.some(id => typeof id !== 'string')) {
    fail('unranked must be an array of ids');
  }
  if (new Set(snapshot.unranked).size !== snapshot.unranked.length) fail('unranked contains duplicates');
  for (const id of snapshot.unranked) {
    if (seen.has(id)) fail(`id ${id} is both ranked and unranked`);
  }
  if (!Array.isArray(snapshot.sources)) fail('sources must be an array');
  if (typeof snapshot.fetchedAt !== 'string' || Number.isNaN(Date.parse(snapshot.fetchedAt))) {
    fail('fetchedAt must be a date string');
  }
  if (typeof snapshot.measured !== 'boolean') fail('measured must be a boolean');
  if (typeof snapshot.offline !== 'boolean') fail('offline must be a boolean');
  if (!snapshot.inputs || typeof snapshot.inputs !== 'object') fail('inputs must be an object');
  if (
    snapshot.overlaySha256 !== undefined &&
    snapshot.overlaySha256 !== null &&
    (typeof snapshot.overlaySha256 !== 'string' || !snapshot.overlaySha256)
  ) {
    fail('overlaySha256 must be a non-empty string or null');
  }
  if (snapshot.capabilities !== undefined) {
    if (!snapshot.capabilities || typeof snapshot.capabilities !== 'object' || Array.isArray(snapshot.capabilities)) {
      fail('capabilities must be a plain object');
    }
    for (const [id, entry] of Object.entries(snapshot.capabilities)) {
      if (!entry || typeof entry !== 'object' || Array.isArray(entry)) {
        fail(`capability entry ${id} must be an object`);
      }
      if (entry.provider !== undefined) {
        fail(`capability entry ${id} must not contain provider (provider data lives in provider catalogs)`);
      }
      if (entry.facts !== undefined) {
        fail(`capability entry ${id} must not contain facts (provider facts live in provider catalogs)`);
      }
      if (!entry.scores || typeof entry.scores !== 'object' || Array.isArray(entry.scores)) {
        fail(`capability scores for ${id} must be an object`);
      }
      for (const [dim, metric] of Object.entries(entry.scores)) {
        if (metric === null) continue;
        if (!metric || typeof metric !== 'object' || Array.isArray(metric)) {
          fail(`capability score ${id}.${dim} must be an object or null`);
        }
        if (!isFiniteNumber(metric.value)) {
          fail(`capability score ${id}.${dim} value must be finite`);
        }
        if (metric.percentile !== undefined && !isFiniteNumber(metric.percentile)) {
          fail(`capability score ${id}.${dim} percentile must be finite`);
        }
      }
    }
  }
}

function overlayRowsOf(overlay) {
  if (Array.isArray(overlay)) return overlay;
  if (Array.isArray(overlay?.rows)) return overlay.rows;
  return [];
}

function dateOnly(value) {
  return typeof value === 'string' && value ? value.slice(0, 10) : null;
}

export function buildCapabilityInputs({
  models = [],
  lmarenaWebdevById = new Map(),
  livebenchById = new Map(),
  benchlmById = new Map(),
  swebenchById = new Map(),
  lmarena = null,
  livebench = null,
  benchlm = null,
  swebenchMultilingual = null,
} = {}) {
  return {
    models,
    lmarenaWebdevById,
    livebenchById,
    benchlmById,
    swebenchById,
    dates: {
      lmarenaWebdev: dateOnly(lmarena?.configs?.webdev?.publishDate) ?? dateOnly(lmarena?.fetchedAt),
      livebench: dateOnly(livebench?.fetchedAt) ?? dateOnly(livebench?.releaseDate),
      benchlm: dateOnly(benchlm?.fetchedAt),
      swebenchMultilingual: dateOnly(swebenchMultilingual?.fetchedAt),
    },
  };
}

function hasUsableLmarenaItems(lmarena) {
  if (!lmarena || !isOkStatus(lmarena.status)) return false;
  const entry = lmarena.configs?.webdev;
  if (!entry || entry.status !== 'ok' || !Array.isArray(entry.items)) return false;
  return entry.items.some(item => item && isFiniteNumber(item.rating));
}

function hasUsableLivebenchItems(livebench) {
  if (!livebench || !isOkStatus(livebench.status) || !Array.isArray(livebench.items)) return false;
  return livebench.items.some(item => item && isFiniteNumber(livebenchComposite(item)));
}

function hasUsableBenchlmItems(benchlm) {
  if (!benchlm || !isOkStatus(benchlm.status) || !Array.isArray(benchlm.items)) return false;
  return benchlm.items.some(item => item && isFiniteNumber(benchlmComposite(item)));
}

function hasUsableSwebenchItems(swebench) {
  if (!swebench || !isOkStatus(swebench.status) || !Array.isArray(swebench.items)) return false;
  return swebench.items.some(item => item && isFiniteNumber(item.score));
}

export function scoreSnapshot({
  models: inputModels = [],
  catalogs = [],
  lmarena = null,
  livebench = null,
  benchlm = null,
  swebenchMultilingual = null,
  overlay = null,
  bundledRows = [],
  now = () => new Date(),
  offline = false,
  previousFetchedAt = null,
  overlaySha256 = null,
} = {}) {
  const nowDate = typeof now === 'function' ? now() : now;
  const currentIso = (nowDate instanceof Date ? nowDate : new Date(nowDate)).toISOString();
  const fetchedAt = previousFetchedAt ?? currentIso;
  const updatedToday = fetchedAt.slice(0, 10);

  const models = uniqueModels(inputModels, catalogs);
  const alias = buildAliasIndex(models);
  const sourceWarnings = [];
  const lmarenaWebdevById = matchLmarenaWebdev(alias, lmarena, sourceWarnings);
  const livebenchById = matchLivebench(alias, livebench, sourceWarnings);
  const benchlmById = matchBenchlm(alias, benchlm, sourceWarnings);
  const swebenchById = matchSwebench(alias, swebenchMultilingual, sourceWarnings);

  const overlayById = new Map();
  const overlayRows = overlayRowsOf(overlay);
  for (const row of overlayRows) {
    if (row && typeof row.id === 'string') overlayById.set(row.id, row);
  }
  const bundledById = new Map();
  for (const row of bundledRows ?? []) {
    if (row && typeof row.id === 'string') bundledById.set(row.id, row);
  }

  // Family raw scores and their 0..99 normalized maps.
  const lmarenaRaw = new Map();
  for (const [id, item] of lmarenaWebdevById) {
    if (isFiniteNumber(item?.rating)) lmarenaRaw.set(id, item.rating);
  }
  const lmarenaNorm = percentileMap(lmarenaRaw);

  const livebenchFamilyRaw = new Map();
  for (const [id, item] of livebenchById) {
    const composite = livebenchComposite(item);
    if (isFiniteNumber(composite)) livebenchFamilyRaw.set(id, composite);
  }
  const benchlmFamilyRaw = new Map();
  for (const [id, item] of benchlmById) {
    const composite = benchlmComposite(item);
    if (isFiniteNumber(composite)) benchlmFamilyRaw.set(id, composite);
  }
  const livebenchBenchlmRaw = new Map();
  const livebenchBenchlmSupplier = new Map();
  const familyIds = new Set([...livebenchFamilyRaw.keys(), ...benchlmFamilyRaw.keys()]);
  for (const id of familyIds) {
    if (livebenchFamilyRaw.has(id)) {
      livebenchBenchlmRaw.set(id, livebenchFamilyRaw.get(id));
      livebenchBenchlmSupplier.set(id, 'livebench');
    } else if (benchlmFamilyRaw.has(id)) {
      livebenchBenchlmRaw.set(id, benchlmFamilyRaw.get(id));
      livebenchBenchlmSupplier.set(id, 'benchlm');
    }
  }
  const livebenchBenchlmNorm = percentileMap(livebenchBenchlmRaw);

  const swebenchRaw = new Map();
  for (const [id, item] of swebenchById) {
    if (isFiniteNumber(item?.score)) swebenchRaw.set(id, item.score);
  }
  const swebenchNorm = percentileMap(swebenchRaw);

  // Extra percentile maps used by the backend focus signal and capabilities.
  const livebenchCodingPercentiles = percentileMap(rawFieldMap(livebenchById, 'coding'));
  const benchlmCodingPercentiles = percentileMap(rawFieldMap(benchlmById, 'coding'));
  const livebenchReasoningPercentiles = percentileMap(rawFieldMap(livebenchById, 'reasoning'));
  const livebenchLongAgenticPercentiles = percentileMap(rawFieldMap(livebenchById, 'longAgentic'));
  const benchlmReasoningPercentiles = percentileMap(rawFieldMap(benchlmById, 'reasoning'));
  const benchlmAgenticPercentiles = percentileMap(rawFieldMap(benchlmById, 'agentic'));

  const finalRankById = new Map();
  const plans = new Map();
  for (const model of models) {
    const id = model.id;
    const components = [];
    if (lmarenaNorm.has(id)) {
      components.push({ family: 'lmarena', source: 'lmarena', value: lmarenaNorm.get(id) });
    }
    if (livebenchBenchlmNorm.has(id)) {
      components.push({
        family: 'livebench-benchlm',
        source: livebenchBenchlmSupplier.get(id),
        value: livebenchBenchlmNorm.get(id),
      });
    }
    if (swebenchNorm.has(id)) {
      components.push({ family: 'swebench-multilingual', source: 'swebench-multilingual', value: swebenchNorm.get(id) });
    }
    plans.set(id, components);
    if (components.length > 0) {
      finalRankById.set(id, clamp(Math.round(meanOf(components.map(component => component.value))), 1, 99));
    }
  }

  const backendSignals = new Map();
  const backendSourceById = new Map();
  for (const model of models) {
    const id = model.id;
    const signalParts = [];
    const signalSources = [];
    if (swebenchNorm.has(id)) {
      signalParts.push(swebenchNorm.get(id));
      signalSources.push('swebench-multilingual');
    }
    if (livebenchCodingPercentiles.has(id)) {
      signalParts.push(livebenchCodingPercentiles.get(id));
      signalSources.push('livebench');
    }
    if (benchlmCodingPercentiles.has(id)) {
      signalParts.push(benchlmCodingPercentiles.get(id));
      signalSources.push('benchlm');
    }
    if (signalParts.length > 0) {
      backendSignals.set(id, meanOf(signalParts));
      backendSourceById.set(id, signalSources);
    }
  }

  const signals = {
    lmarena: lmarenaNorm,
    finalRank: finalRankById,
    backend: backendSignals,
    backendSources: backendSourceById,
    top: {
      lmarena: topQuartile(lmarenaNorm),
      general: topQuartile(finalRankById),
      backend: topQuartile(backendSignals),
    },
  };

  const rows = [];
  const unranked = [];
  for (const model of models) {
    const id = model.id;
    const components = plans.get(id) ?? [];
    let basis = null;
    let rank = null;
    const rowSources = [];
    const noteParts = [];

    if (components.length > 0) {
      rank = finalRankById.get(id);
      if (components.length >= 2) {
        basis = 'blended';
      } else {
        const [only] = components;
        if (only.family === 'lmarena') basis = 'lmarena-webdev';
        else if (only.family === 'livebench-benchlm') basis = only.source;
        else basis = 'swebench-multilingual';
      }
      for (const component of components) {
        if (!rowSources.includes(component.source)) rowSources.push(component.source);
      }
      if (components.length >= 2) {
        noteParts.push(`blended: ${components.map(component => `${component.family} ${component.value}`).join(', ')}`);
      } else {
        noteParts.push(`${components[0].family} ${components[0].value}`);
      }
    } else {
      const overlayRow = overlayById.get(id);
      const bundledRow = bundledById.get(id);
      if (overlayRow && isFiniteNumber(overlayRow.rank) && overlayRow.rank >= 0 && overlayRow.rank <= 99) {
        basis = 'agent-overlay';
        rank = Math.round(overlayRow.rank);
        rowSources.push('agent-overlay');
        noteParts.push(overlayRow.notes || 'agent-scored');
      } else if (bundledRow && isFiniteNumber(bundledRow.rank)) {
        basis = 'bundled';
        rank = bundledRow.rank;
        rowSources.push('bundled');
        noteParts.push('carried from bundled table');
      }
    }

    if (basis == null) {
      unranked.push(id);
      continue;
    }

    const focusWeights = {};
    for (const flag of FLAGS) {
      focusWeights[flag] = resolveFlags({
        id,
        flag,
        signals,
        overlayById,
        bundledById,
        sources: rowSources,
        notes: noteParts,
      });
    }

    rows.push({
      id,
      rank,
      focusWeights,
      notes: noteParts.join('; '),
      updated: updatedToday,
      sources: rowSources,
      basis,
    });
  }

  const capabilityInputs = buildCapabilityInputs({
    models,
    lmarenaWebdevById,
    livebenchById,
    benchlmById,
    swebenchById,
    lmarena,
    livebench,
    benchlm,
    swebenchMultilingual,
  });
  const capabilities = buildCapabilities(capabilityInputs);

  const warnings = [];
  const payloads = [
    ['lmarena', lmarena],
    ['livebench', livebench],
    ['benchlm', benchlm],
    ['swebench-multilingual', swebenchMultilingual],
  ];
  for (const [name, payload] of payloads) {
    if (Array.isArray(payload?.warnings)) {
      for (const warning of payload.warnings) {
        if (typeof warning === 'string' && warning) warnings.push(warning);
      }
    }
    if (typeof payload?.error === 'string' && payload.error) warnings.push(`${name}: ${payload.error}`);
  }
  for (const warning of sourceWarnings) warnings.push(warning);
  if (unranked.length > 0) {
    warnings.push(`${unranked.length} unranked model(s) excluded (rank -1): ${unranked.join(', ')}`);
  }
  const uniqueWarnings = [...new Set(warnings)];

  const lmarenaWebdevConfig = lmarena?.configs?.webdev;
  const benchlmWarnings = Array.isArray(benchlm?.warnings) && benchlm.warnings.length > 0 ? { warnings: benchlm.warnings } : {};
  const sources = [
    {
      name: 'lmarena',
      status: lmarena?.status ?? 'error',
      configs: {
        webdev: {
          status: lmarenaWebdevConfig?.status ?? 'error',
          publishDate: lmarenaWebdevConfig?.publishDate ?? null,
        },
      },
      fetchedAt: lmarena?.fetchedAt ?? null,
    },
    {
      name: 'livebench',
      status: livebench?.status ?? 'error',
      releaseDate: livebench?.releaseDate ?? null,
      fetchedAt: livebench?.fetchedAt ?? null,
      items: livebench?.items?.length ?? 0,
    },
    {
      name: 'benchlm',
      status: benchlm?.status ?? 'error',
      fetchedAt: benchlm?.fetchedAt ?? null,
      items: benchlm?.items?.length ?? 0,
      attribution: 'Data from BenchLM.ai',
      ...benchlmWarnings,
    },
    {
      name: 'swebench-multilingual',
      status: swebenchMultilingual?.status ?? 'error',
      fetchedAt: swebenchMultilingual?.fetchedAt ?? null,
      items: swebenchMultilingual?.items?.length ?? 0,
    },
    { name: 'agent-overlay', status: overlay ? 'ok' : 'skipped', items: overlayRows.length },
    { name: 'bundled', status: 'ok', items: bundledRows.length },
  ];

  const measured =
    hasUsableLmarenaItems(lmarena) ||
    hasUsableLivebenchItems(livebench) ||
    hasUsableBenchlmItems(benchlm) ||
    hasUsableSwebenchItems(swebenchMultilingual);

  const snapshot = {
    version: 2,
    fetchedAt,
    measured,
    offline: Boolean(offline),
    overlaySha256: overlaySha256 ?? null,
    sources,
    inputs: {
      lmarena: {
        status: lmarena?.status ?? 'error',
        fetchedAt: lmarena?.fetchedAt ?? null,
        configs: lmarena?.configs ?? {},
      },
      livebench: {
        status: livebench?.status ?? 'error',
        fetchedAt: livebench?.fetchedAt ?? null,
        releaseDate: livebench?.releaseDate ?? null,
        items: livebench?.items ?? [],
      },
      benchlm: {
        status: benchlm?.status ?? 'error',
        fetchedAt: benchlm?.fetchedAt ?? null,
        items: benchlm?.items ?? [],
        attribution: 'Data from BenchLM.ai',
      },
      swebenchMultilingual: {
        status: swebenchMultilingual?.status ?? 'error',
        fetchedAt: swebenchMultilingual?.fetchedAt ?? null,
        items: swebenchMultilingual?.items ?? [],
      },
    },
    capabilities,
    rows,
    unranked,
    warnings: uniqueWarnings,
  };
  validateSnapshot(snapshot);
  return snapshot;
}
