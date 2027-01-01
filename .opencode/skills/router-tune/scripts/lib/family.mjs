import { catalogSha256, isAccessibleModel } from './catalog.mjs';
import { PROVIDER_IDS, getProvider } from './providers.mjs';
import { effectiveRank } from './rank.mjs';

export const FAMILY_NAMES = Object.freeze(['fe', 'ms']);
export const FAMILY_BANDS = Object.freeze(['mid', 'top']);
export const FAMILY_SCOPES = Object.freeze(['repo', 'global', 'both']);
export const FAMILY_TIERS = Object.freeze(['fast', 'medium', 'heavy']);
export const FAMILY_MIN_CONTEXT = 128000;

// fe maps onto the existing `ui` focus weight (which also awards the image
// modality bonus in effectiveRank); ms maps onto `backend`.
export const FAMILY_FOCUS = Object.freeze({ fe: 'ui', ms: 'backend' });

const TIER_SHAPE = Object.freeze({
  fast: Object.freeze({ costRatio: 1, steps: 30 }),
  medium: Object.freeze({ costRatio: 2, steps: 60 }),
  heavy: Object.freeze({ costRatio: 2, steps: 120 }),
});

const PREFIX_RE = /^[a-z][a-z0-9-]*$/;
const EPSILON = 1e-9;

export function familyPresetName(prefix, family, band) {
  return `${prefix}-${family}-${band}`;
}

export function familyPresetNames(prefix = 'mycopilot') {
  const names = [];
  for (const family of FAMILY_NAMES) {
    for (const band of FAMILY_BANDS) names.push(familyPresetName(prefix, family, band));
  }
  return names;
}

export function familyFallbackChain(family, band) {
  return [`myopencode-${family}-${band}`, `myopencode-${family}-base`, 'myopencode-quota-fallback'];
}

function isDeprecated(model) {
  return model.deprecated === true || model.status === 'deprecated' || model.status === 'retired';
}

export function isEligibleFamilyModel(model, provider, row) {
  if (!model || typeof model !== 'object') return false;
  if (model.provider !== provider) return false;
  if (!isAccessibleModel(model)) return false;
  if (typeof model.id !== 'string' || !model.id) return false;
  if (model.id.toLowerCase() === 'auto') return false;
  if (model.tools !== true) return false;
  if (model.training === true) return false;
  if (isDeprecated(model)) return false;
  if (typeof model.blendUsd !== 'number' || !Number.isFinite(model.blendUsd)) return false;
  if (!(Number(model.context) >= FAMILY_MIN_CONTEXT)) return false;
  if (!row || !Number.isFinite(row.rank) || row.rank < 0) return false;
  return true;
}

function releaseTime(model) {
  const time = Date.parse(model?.releaseDate ?? '');
  return Number.isFinite(time) ? time : -Infinity;
}

function compareNewerFirst(a, b) {
  return releaseTime(b.model) - releaseTime(a.model);
}

function compareIdAsc(a, b) {
  const left = String(a.model.id);
  const right = String(b.model.id);
  if (left === right) return 0;
  return left < right ? -1 : 1;
}

// fast: cheapest; ties prefer the stronger, newer, then lexicographically first model.
function sortCheapest(entries) {
  return [...entries].sort(
    (a, b) => a.model.blendUsd - b.model.blendUsd || b.rank - a.rank || compareNewerFirst(a, b) || compareIdAsc(a, b),
  );
}

// value/rank picks: strongest effective rank; ties prefer cheaper, newer, then first id.
function sortBest(entries) {
  return [...entries].sort(
    (a, b) => b.rank - a.rank || a.model.blendUsd - b.model.blendUsd || compareNewerFirst(a, b) || compareIdAsc(a, b),
  );
}

function selectFamily(entries) {
  const fast = sortCheapest(entries)[0];
  const twoX = fast.model.blendUsd * 2 + EPSILON;
  const fiveX = fast.model.blendUsd * 5 + EPSILON;

  // The cheapest model is always inside the 2x window, so this pool is non-empty.
  const valuePool = entries.filter(entry => entry.model.blendUsd <= twoX);
  const valuePick = sortBest(valuePool)[0] ?? fast;

  const midPool = entries.filter(entry => entry.model.blendUsd <= fiveX && entry.rank > valuePick.rank);
  const midHeavy = midPool.length > 0 ? sortBest(midPool)[0] : valuePick;

  const topHeavy = sortBest(entries)[0];
  return { fast, valuePick, midHeavy, topHeavy };
}

function focusLabel(family) {
  return family === 'fe' ? 'front-end' : 'microservice';
}

function tierLabel(tier) {
  return tier === 'fast' ? 'fast' : tier === 'medium' ? 'medium' : 'high-reasoning';
}

// Descriptions always describe the actually selected blend-proxy model: the
// template's description names OpenCode/Go models and prices, so it is never
// copied. `free` is claimed only when the selected model's blended price is 0.
function generatedDescription({ provider, family, band, tier, entry, focus }) {
  const head = `${focusLabel(family)} ${band} ${tierLabel(tier)} tier for ${provider} ` + `(${focus} focus, rank ${entry.row.rank}/99): `;
  const price = `$${entry.model.blendUsd.toFixed(3)}/1M`;
  const notes = ['blended token-price proxy', 'no published quota'];
  if (tier === 'fast') {
    notes.unshift('read-only exploration');
    if (entry.model.blendUsd === 0) notes.unshift('free');
  }
  return `${head}${entry.model.configId} at ${price} (${notes.join('; ')}).`;
}

function buildTierConfig({ provider, family, band, tier, entry, focus, templatePresets }) {
  const templateTier = templatePresets[`myopencode-${family}-${band}`]?.[tier] ?? null;
  const config = {
    model: entry.model.configId,
    ...TIER_SHAPE[tier],
  };
  // Only copy metadata that already exists on the matching myopencode tier;
  // never invent a variant/effort or a sealed fast tier.
  if (templateTier && Object.prototype.hasOwnProperty.call(templateTier, 'readOnly')) {
    config.readOnly = templateTier.readOnly;
  }
  config.description = generatedDescription({ provider, family, band, tier, entry, focus });
  if (Array.isArray(templateTier?.whenToUse)) {
    config.whenToUse = [...templateTier.whenToUse];
  }
  return config;
}

function buildPresetBody({ provider, family, band, selection, focus, templatePresets }) {
  const heavyEntry = band === 'mid' ? selection.midHeavy : selection.topHeavy;
  const tiers = {
    fast: selection.fast,
    medium: selection.valuePick,
    heavy: heavyEntry,
  };
  const body = {};
  for (const tier of FAMILY_TIERS) {
    body[tier] = buildTierConfig({
      provider,
      family,
      band,
      tier,
      entry: tiers[tier],
      focus,
      templatePresets,
    });
  }
  return body;
}

function buildFallbackMapping(provider, family, band) {
  const mapping = { [provider]: familyFallbackChain(family, band) };
  for (const other of [...PROVIDER_IDS].filter(id => id !== provider).sort()) {
    mapping[other] = [];
  }
  return mapping;
}

function toDate(now) {
  const value = typeof now === 'function' ? now() : (now ?? new Date());
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) throw new Error(`invalid family plan clock: ${value}`);
  return date;
}

export function buildFamilyPlan(input = {}) {
  const {
    provider,
    prefix = 'mycopilot',
    scope = 'repo',
    catalog,
    ranking,
    mergedPresets = {},
    now,
    catalogPath = null,
    warnings = [],
  } = input;

  if (typeof provider !== 'string' || !provider) throw new Error('family plan requires a provider id');
  const policy = getProvider(provider);
  if (policy.costPolicy !== 'blend-proxy') {
    throw new Error(`family presets require a blend-proxy provider (github-copilot), got ${provider}`);
  }
  if (typeof prefix !== 'string' || !PREFIX_RE.test(prefix)) {
    throw new Error(`invalid preset prefix: ${prefix}`);
  }
  if (!FAMILY_SCOPES.includes(scope)) {
    throw new Error(`invalid scope: ${scope} (use ${FAMILY_SCOPES.join('|')})`);
  }
  if (!catalog || typeof catalog !== 'object' || !Array.isArray(catalog.models)) {
    throw new Error('family plan requires a provider catalog with models');
  }
  if (catalog.models.length === 0) {
    throw new Error(`provider catalog for ${provider} has no models`);
  }
  if (typeof catalog.fetchedAt !== 'string' || !catalog.fetchedAt) {
    throw new Error('family plan requires catalog fetchedAt');
  }
  if (!ranking || typeof ranking !== 'object' || !Array.isArray(ranking.rows)) {
    throw new Error('family plan requires ranking rows');
  }
  if (typeof ranking.sha256 !== 'string' || !ranking.sha256) {
    throw new Error('family plan requires a ranking sha256 pin; run profile.mjs refresh first');
  }
  if (typeof ranking.source !== 'string' || !ranking.source) {
    throw new Error('family plan requires a ranking source pin; run profile.mjs refresh first');
  }
  if (ranking.rows.length === 0) {
    throw new Error(`ranking has no rows for ${provider} family plan; run profile.mjs refresh first`);
  }
  // An empty template map is fine: every tier then gets a generated description
  // and only the shape fields (model/costRatio/steps).
  const templatePresets = mergedPresets ?? {};
  if (typeof templatePresets !== 'object' || Array.isArray(templatePresets)) {
    throw new Error('mergedPresets must be an object map');
  }

  const catalogDigest =
    typeof catalog.sha256 === 'string' && catalog.sha256
      ? catalog.sha256
      : catalogSha256({ fetchedAt: catalog.fetchedAt, models: catalog.models });

  const rowsById = new Map();
  for (const row of ranking.rows) {
    if (row && typeof row.id === 'string') rowsById.set(row.id, row);
  }

  const eligible = [];
  for (const model of catalog.models) {
    if (!isEligibleFamilyModel(model, provider, rowsById.get(model?.id))) continue;
    eligible.push(model);
  }
  if (eligible.length === 0) {
    throw new Error(
      `no eligible ${provider} models: need ranked (rank >= 0), tool-capable, non-deprecated, non-auto models ` +
        `with known blended cost and context >= ${FAMILY_MIN_CONTEXT}`,
    );
  }

  const selections = {};
  for (const family of FAMILY_NAMES) {
    const focus = FAMILY_FOCUS[family];
    const entries = eligible.map(model => {
      const row = rowsById.get(model.id);
      return { model, row, rank: effectiveRank(row, model, focus) };
    });
    selections[family] = selectFamily(entries);
  }

  const presets = {};
  const fallbackPresets = {};
  for (const family of FAMILY_NAMES) {
    for (const band of FAMILY_BANDS) {
      const name = familyPresetName(prefix, family, band);
      presets[name] = buildPresetBody({
        provider,
        family,
        band,
        selection: selections[family],
        focus: FAMILY_FOCUS[family],
        templatePresets,
      });
      fallbackPresets[name] = buildFallbackMapping(provider, family, band);
    }
  }

  const unrankedModels = Array.isArray(ranking.unranked) ? [...ranking.unranked] : [];
  const planWarnings = [];
  if (unrankedModels.length > 0) {
    planWarnings.push(`${unrankedModels.length} unranked model(s) excluded (rank -1): ${unrankedModels.join(', ')}`);
  }
  for (const warning of warnings) {
    if (warning && !planWarnings.includes(warning)) planWarnings.push(warning);
  }

  const generatedAt = toDate(now).toISOString();

  return {
    kind: 'family',
    provider,
    prefix,
    scope,
    presets,
    fallbackPresets,
    catalogPath,
    catalogFetchedAt: catalog.fetchedAt,
    catalogSha256: catalogDigest,
    rankingSource: ranking.source,
    rankingSha256: ranking.sha256,
    rankingFreshness: ranking.freshness ?? null,
    unrankedModels,
    generatedAt,
    warnings: planWarnings,
  };
}
