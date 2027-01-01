import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, readFileSync, existsSync, mkdirSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { parseJsonc } from './lib/jsonc.mjs';
import { snapshot, atomicWrite, validateCandidate, applyPlan, ensureRegions, findRegion } from './lib/profile-file.mjs';
import { globalPaths } from './lib/repo.mjs';

const tmp = () => mkdtempSync(join(tmpdir(), 'rt-w-'));

test('snapshot keeps the original and writes into versionsDir', () => {
  const dir = tmp();
  const file = join(dir, 'overrides.jsonc');
  writeFileSync(file, '{}\n');
  const versions = join(dir, 'versions');
  mkdirSync(versions, { recursive: true });
  const out = snapshot(file, versions, '20261213-101500', 'mix-ui-q30');
  assert.ok(out && existsSync(out));
  assert.equal(readFileSync(out, 'utf8'), '{}\n');
});

test('snapshot returns null for a file that does not exist yet', () => {
  const dir = tmp();
  assert.equal(snapshot(join(dir, 'missing.jsonc'), join(dir, 'v'), 't', 'l'), null);
});

test('atomicWrite replaces content and leaves no temp file', () => {
  const dir = tmp();
  const file = join(dir, 'a.jsonc');
  writeFileSync(file, 'old');
  atomicWrite(file, 'new');
  assert.equal(readFileSync(file, 'utf8'), 'new');
  assert.equal(
    readdirSync(dir).some(n => n.endsWith('.tmp')),
    false,
  );
});

test('atomicWrite retries a locked file instead of throwing immediately', () => {
  const dir = tmp();
  const file = join(dir, 'b.jsonc');
  writeFileSync(file, 'old');
  let calls = 0;
  assert.doesNotThrow(() =>
    atomicWrite(file, 'new', {
      retries: 3,
      delayMs: 1,
      _rename: () => {
        calls += 1;
        if (calls < 3) {
          const error = new Error('locked');
          error.code = 'EPERM';
          throw error;
        }
      },
    }),
  );
  assert.equal(calls, 3);
});

const plan = {
  preset: 'mix-ui-q30',
  tier: 'medium',
  pct: 30,
  tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 2.6 },
  baseline: { blendUsd: 0.39, costRatio: 2 },
};
const catalog = { models: [{ provider: 'opencode-go', id: 'glm-5.3', configId: 'opencode-go/glm-5.3', blendUsd: 1.46 }] };

const goodText =
  '{\r\n  "presets": {\r\n    "mix-ui-q30": { "fast": {"model":"a"}, "medium": {"model":"opencode-go/glm-5.3"}, "heavy": {"model":"c"} }\r\n  }\r\n}\r\n';

test('validateCandidate accepts a well-formed generated preset', () => {
  assert.deepEqual(validateCandidate({ text: goodText, plan, catalog, before: goodText }), []);
});

test('validateCandidate rejects an id that is not in the catalog', () => {
  const text = '{ "presets": { "mix-ui-q30": { "fast": {"model":"a"}, "medium": {"model":"opencode-go/nope"}, "heavy": {"model":"c"} } } }';
  const errors = validateCandidate({ text, plan, catalog, before: '' });
  assert.ok(errors.some(e => /catalog/i.test(e)));
});

test('validateCandidate rejects a double provider prefix', () => {
  const bad = { ...plan, tierConfig: { model: 'opencode/opencode/hy4-flash-free', costRatio: 1 } };
  const errors = validateCandidate({ text: '{}', plan: bad, catalog, before: '{}' });
  assert.ok(errors.some(e => /double/i.test(e)));
});

test('validateCandidate rejects a ratio above the ceiling', () => {
  const hot = { ...plan, tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 9 } };
  const errors = validateCandidate({ text: goodText, plan: hot, catalog, before: goodText });
  assert.ok(errors.some(e => /ceiling/i.test(e)));
});

test('validateCandidate rejects a preset missing a tier', () => {
  const text = '{ "presets": { "mix-ui-q30": { "fast": {"model":"a"}, "medium": {"model":"opencode-go/glm-5.3"} } } }';
  const errors = validateCandidate({ text, plan, catalog, before: '' });
  assert.ok(errors.some(e => /tier/i.test(e)));
});

test('validateCandidate rejects changed bytes outside the regions', () => {
  const before = '{\r\n  "rules": ["keep me"]\r\n}\r\n';
  const after = '{\r\n  "rules": ["changed"]\r\n}\r\n';
  const errors = validateCandidate({ text: after, plan, catalog, before });
  assert.ok(errors.some(e => /outside/i.test(e)));
});

test('validateCandidate reports unparseable text instead of throwing', () => {
  const errors = validateCandidate({ text: '{ nope ', plan, catalog, before: '' });
  assert.ok(errors.some(e => /parse/i.test(e)));
});

test('applyPlan captures a baseline once and never overwrites it', () => {
  const { applyPlan } = require_profile_file();
  const dir = tmp();
  const overrideFile = join(dir, 'opencode-model-router.overrides.jsonc');
  writeFileSync(overrideFile, '{\r\n  "presets": {}\r\n}\r\n');
  const paths = {
    overrideFile,
    profilesDir: join(dir, 'router-profiles'),
    versionsDir: join(dir, 'router-profiles', 'versions'),
    baselineFile: join(dir, 'router-profiles', 'baseline', 'opencode-model-router.overrides.jsonc'),
  };
  const fullPlan = {
    preset: 'mix-x-q10',
    tier: 'medium',
    pct: 10,
    tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 2 },
    presetBody: { fast: { model: 'a' }, medium: { model: 'opencode-go/glm-5.3' }, heavy: { model: 'c' } },
    fallbackMapping: { 'opencode-go': ['myopencode-go'] },
    baseline: { blendUsd: 0.39, costRatio: 2 },
  };
  applyPlan({ paths, plan: fullPlan, catalog, stamp: '20261213-100000' });
  const first = readFileSync(paths.baselineFile, 'utf8');
  writeFileSync(overrideFile, '{\r\n  "presets": {}\r\n}\r\n');
  applyPlan({ paths, plan: fullPlan, catalog, stamp: '20261213-100001' });
  assert.equal(readFileSync(paths.baselineFile, 'utf8'), first);
});

test('applyPlan records a missing override file instead of inventing a baseline', () => {
  const { applyPlan } = require_profile_file();
  const dir = tmp();
  const paths = {
    overrideFile: join(dir, 'missing.jsonc'),
    profilesDir: join(dir, 'router-profiles'),
    versionsDir: join(dir, 'router-profiles', 'versions'),
    baselineFile: join(dir, 'router-profiles', 'baseline', 'opencode-model-router.overrides.jsonc'),
  };
  applyPlan({
    paths,
    plan: {
      preset: 'mix-y-q10',
      tier: 'medium',
      pct: 10,
      tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 2 },
      presetBody: { fast: { model: 'a' }, medium: { model: 'opencode-go/glm-5.3' }, heavy: { model: 'c' } },
      fallbackMapping: {},
      baseline: { blendUsd: 0.39, costRatio: 2 },
    },
    catalog,
    stamp: '20261213-100002',
  });
  assert.equal(existsSync(paths.baselineFile), false);
  assert.equal(existsSync(join(paths.profilesDir, 'baseline', 'absent')), true);
});

function require_profile_file() {
  return { applyPlan };
}

test('a second apply keeps the first preset and its fallback', () => {
  const dir = tmp();
  const overrideFile = join(dir, 'opencode-model-router.overrides.jsonc');
  writeFileSync(overrideFile, '{\r\n  "presets": {}\r\n}\r\n');
  const paths = {
    overrideFile,
    profilesDir: join(dir, 'router-profiles'),
    versionsDir: join(dir, 'router-profiles', 'versions'),
    baselineFile: join(dir, 'router-profiles', 'baseline', 'opencode-model-router.overrides.jsonc'),
  };
  const mk = preset => ({
    preset,
    tier: 'medium',
    pct: 10,
    tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 2 },
    presetBody: { fast: { model: 'a' }, medium: { model: 'opencode-go/glm-5.3' }, heavy: { model: 'c' } },
    fallbackMapping: { 'opencode-go': ['myopencode-go'] },
    baseline: { blendUsd: 0.39, costRatio: 2 },
  });
  applyPlan({ paths, plan: mk('mix-a-q10'), catalog, stamp: '20261213-110000' });
  applyPlan({ paths, plan: mk('mix-b-q20'), catalog, stamp: '20261213-110001' });
  const doc = parseJsonc(readFileSync(overrideFile, 'utf8'));
  assert.deepEqual(Object.keys(doc.presets).sort(), ['mix-a-q10', 'mix-b-q20']);
  assert.deepEqual(Object.keys(doc.fallback.presets).sort(), ['mix-a-q10', 'mix-b-q20']);
});

test("the ratio gate uses the plan's baseline ratio, not a constant", () => {
  const hot = {
    ...plan,
    pct: 0,
    tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 9 },
    baseline: { blendUsd: 0.39, costRatio: 8 },
  };
  const errors = validateCandidate({ text: goodText, plan: hot, catalog, before: goodText });
  assert.ok(errors.some(e => /ceiling/i.test(e)));

  const ok = { ...hot, tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 8 } };
  assert.deepEqual(validateCandidate({ text: goodText, plan: ok, catalog, before: goodText }), []);
});

test('applyPlan refuses while another run holds the lock', () => {
  const dir = tmp();
  const overrideFile = join(dir, 'opencode-model-router.overrides.jsonc');
  writeFileSync(overrideFile, '{\r\n  "presets": {}\r\n}\r\n');
  const paths = {
    overrideFile,
    profilesDir: join(dir, 'router-profiles'),
    versionsDir: join(dir, 'router-profiles', 'versions'),
    baselineFile: join(dir, 'router-profiles', 'baseline', 'opencode-model-router.overrides.jsonc'),
    lockFile: join(dir, 'router-profiles', '.router-tune.lock'),
  };
  mkdirSync(paths.profilesDir, { recursive: true });
  writeFileSync(paths.lockFile, 'held');
  assert.throws(
    () =>
      applyPlan({
        paths,
        plan: {
          preset: 'mix-lock-q10',
          tier: 'medium',
          pct: 10,
          tierConfig: { model: 'opencode-go/glm-5.3', costRatio: 2 },
          presetBody: { fast: { model: 'a' }, medium: { model: 'opencode-go/glm-5.3' }, heavy: { model: 'c' } },
          fallbackMapping: {},
          baseline: { blendUsd: 0.39, costRatio: 2 },
        },
        catalog,
        stamp: '20261213-110002',
      }),
    /lock/i,
  );
});

test('does not stack a second -free suffix onto an already-free catalog id', () => {
  const freeCatalog = { models: [{ provider: 'opencode', id: 'hy4-flash-free', configId: 'opencode/hy4-flash-free' }] };
  const badPlan = { ...plan, tierConfig: { model: 'opencode/hy4-flash-free-free', costRatio: 2 } };
  const errors = validateCandidate({ text: '{}', plan: badPlan, catalog: freeCatalog, before: '{}' });
  assert.ok(errors.some(e => /catalog/i.test(e)));
});

// --- Task 5a: global paths, safe marker insertion and family plans ---

const globalFixture = readFileSync(new URL('../fixtures/overrides-global-no-markers.jsonc', import.meta.url), 'utf8').replace(
  /\r?\n/g,
  '\r\n',
);

// Removes each managed region from the opening marker line through the close
// marker line (including line endings); what remains must match the original.
function stripManagedBlocks(text) {
  let out = text;
  for (const name of ['presets', 'fallback']) {
    const found = findRegion(out, name);
    if (!found) continue;
    const lineStart = out.lastIndexOf('\n', found.openStart) + 1;
    const closeEnd = found.closeStart + found.region.close.length;
    const nextBreak = out.indexOf('\n', closeEnd);
    const lineEnd = nextBreak === -1 ? out.length : nextBreak + 1;
    out = out.slice(0, lineStart) + out.slice(lineEnd);
  }
  return out;
}

const familyNames = ['mycopilot-fe-mid', 'mycopilot-fe-top', 'mycopilot-ms-mid', 'mycopilot-ms-top'];
const familyCatalog = {
  models: [
    { provider: 'github-copilot', id: 'gpt-4o-mini', configId: 'github-copilot/gpt-4o-mini' },
    { provider: 'github-copilot', id: 'gpt-4o', configId: 'github-copilot/gpt-4o' },
    { provider: 'github-copilot', id: 'claude-sonnet-4', configId: 'github-copilot/claude-sonnet-4' },
  ],
};
const familyMergedPresets = {
  'myopencode-fe-mid': {},
  'myopencode-fe-top': {},
  'myopencode-fe-base': {},
  'myopencode-ms-mid': {},
  'myopencode-ms-top': {},
  'myopencode-ms-base': {},
  'myopencode-quota-fallback': {},
};

function makeFamilyPlan(patchPreset = null, patchFallback = null) {
  const presets = {};
  const fallbackPresets = {};
  for (const name of familyNames) {
    const [, family, band] = name.split('-');
    presets[name] = patchPreset?.(name) ?? {
      fast: { model: 'github-copilot/gpt-4o-mini', costRatio: 1, steps: 30 },
      medium: { model: 'github-copilot/gpt-4o', costRatio: 2, steps: 60 },
      heavy: {
        model: band === 'top' ? 'github-copilot/claude-sonnet-4' : 'github-copilot/gpt-4o',
        costRatio: 2,
        steps: 120,
      },
    };
    fallbackPresets[name] = patchFallback?.(name) ?? {
      'github-copilot': [`myopencode-${family}-${band}`, `myopencode-${family}-base`, 'myopencode-quota-fallback'],
      opencode: [],
      'opencode-go': [],
    };
  }
  return {
    kind: 'family',
    provider: 'github-copilot',
    prefix: 'mycopilot',
    scope: 'global',
    presets,
    fallbackPresets,
  };
}

test('globalPaths stores override, lock, baseline and versions under the home config dir', () => {
  const home = tmp();
  const paths = globalPaths(home);
  assert.equal(paths.opencodeDir, join(home, '.config', 'opencode'));
  assert.equal(paths.overrideFile, join(home, '.config', 'opencode', 'opencode-model-router.overrides.jsonc'));
  assert.equal(paths.profilesDir, join(home, '.config', 'opencode', 'router-tune'));
  assert.equal(paths.versionsDir, join(home, '.config', 'opencode', 'router-tune', 'versions'));
  assert.equal(paths.baselineFile, join(home, '.config', 'opencode', 'router-tune', 'baseline', 'opencode-model-router.overrides.jsonc'));
  assert.equal(paths.lockFile, join(home, '.config', 'opencode', '.router-tune.lock'));
});

test('ensureRegions rejects malformed and duplicate region markers', () => {
  const openOnly = '{\r\n  "presets": {\r\n    // >>> router-tune:presets (managed) >>>\r\n  }\r\n}\r\n';
  assert.throws(() => ensureRegions(openOnly), /malformed/i);
  const duplicated =
    '{\r\n  "presets": {\r\n' +
    '    // >>> router-tune:presets (managed) >>>\r\n    // <<< router-tune:presets <<<\r\n' +
    '    // >>> router-tune:presets (managed) >>>\r\n    // <<< router-tune:presets <<<\r\n' +
    '  }\r\n}\r\n';
  assert.throws(() => ensureRegions(duplicated), /duplicate/i);
});

test('family apply into a no-marker global override inserts markers and preserves outside bytes', () => {
  const home = tmp();
  const paths = globalPaths(home);
  mkdirSync(paths.opencodeDir, { recursive: true });
  writeFileSync(paths.overrideFile, globalFixture);
  const plan = makeFamilyPlan();
  const stamp = '20270101-100000';
  applyPlan({ paths, plan, catalog: familyCatalog, stamp, mergedPresets: familyMergedPresets });

  const after = readFileSync(paths.overrideFile, 'utf8');
  assert.ok(findRegion(after, 'presets'));
  assert.ok(findRegion(after, 'fallback'));
  assert.equal(stripManagedBlocks(after), globalFixture);

  const doc = parseJsonc(after);
  for (const name of familyNames) {
    assert.deepEqual(Object.keys(doc.presets[name]).sort(), ['fast', 'heavy', 'medium']);
    assert.deepEqual(Object.keys(doc.fallback.presets[name]).sort(), ['github-copilot', 'opencode', 'opencode-go']);
    assert.deepEqual(doc.fallback.presets[name]['github-copilot'], plan.fallbackPresets[name]['github-copilot']);
  }
  assert.ok(doc.presets['myopencode-ms-base']);
  assert.ok(doc.presets['myopencode-quota-fallback']);
  assert.equal(doc.activePreset, 'myopencode-ms-base');
  assert.ok(after.includes('// Hand-tuned presets stay untouched.'));

  const versions = readdirSync(paths.versionsDir).filter(name => name.endsWith('.jsonc'));
  assert.equal(versions.length, 1);
  assert.equal(readFileSync(join(paths.versionsDir, versions[0]), 'utf8'), globalFixture);
  assert.equal(readFileSync(paths.baselineFile, 'utf8'), globalFixture);
  assert.equal(existsSync(paths.lockFile), false);
});

test('family apply rejects a hand-written preset name outside the managed region', () => {
  const home = tmp();
  const paths = globalPaths(home);
  mkdirSync(paths.opencodeDir, { recursive: true });
  const conflicted = globalFixture.replace(
    '"presets": {\r\n',
    '"presets": {\r\n    "mycopilot-fe-mid": {\r\n' +
      '      "fast": { "model": "github-copilot/gpt-4o-mini" },\r\n' +
      '      "medium": { "model": "github-copilot/gpt-4o" },\r\n' +
      '      "heavy": { "model": "github-copilot/gpt-4o" }\r\n' +
      '    },\r\n',
  );
  assert.notEqual(conflicted, globalFixture);
  writeFileSync(paths.overrideFile, conflicted);
  assert.throws(
    () =>
      applyPlan({
        paths,
        plan: makeFamilyPlan(),
        catalog: familyCatalog,
        stamp: '20270101-100001',
        mergedPresets: familyMergedPresets,
      }),
    /outside the managed region: mycopilot-fe-mid/,
  );
  assert.equal(readFileSync(paths.overrideFile, 'utf8'), conflicted);
  assert.equal(existsSync(paths.versionsDir), false);
});

test('family validation rejects a model missing from the provider catalog and rolls back', () => {
  const home = tmp();
  const paths = globalPaths(home);
  mkdirSync(paths.opencodeDir, { recursive: true });
  writeFileSync(paths.overrideFile, globalFixture);
  const plan = makeFamilyPlan(name =>
    name === 'mycopilot-ms-top'
      ? {
          fast: { model: 'github-copilot/gpt-4o-mini', costRatio: 1, steps: 30 },
          medium: { model: 'github-copilot/ghost-model', costRatio: 2, steps: 60 },
          heavy: { model: 'github-copilot/gpt-4o', costRatio: 2, steps: 120 },
        }
      : null,
  );
  assert.throws(
    () =>
      applyPlan({
        paths,
        plan,
        catalog: familyCatalog,
        stamp: '20270101-100002',
        mergedPresets: familyMergedPresets,
      }),
    /catalog/i,
  );
  assert.equal(readFileSync(paths.overrideFile, 'utf8'), globalFixture);
});

test('family validation rejects a missing fallback target and rolls back', () => {
  const home = tmp();
  const paths = globalPaths(home);
  mkdirSync(paths.opencodeDir, { recursive: true });
  writeFileSync(paths.overrideFile, globalFixture);
  const plan = makeFamilyPlan(null, name =>
    name === 'mycopilot-fe-top'
      ? {
          'github-copilot': ['myopencode-fe-missing', 'myopencode-quota-fallback'],
          opencode: [],
          'opencode-go': [],
        }
      : null,
  );
  assert.throws(
    () =>
      applyPlan({
        paths,
        plan,
        catalog: familyCatalog,
        stamp: '20270101-100003',
        mergedPresets: familyMergedPresets,
      }),
    /fallback target/i,
  );
  assert.equal(readFileSync(paths.overrideFile, 'utf8'), globalFixture);
});

test('family validation rejects a model from another provider', () => {
  const plan = makeFamilyPlan(name =>
    name === 'mycopilot-fe-mid'
      ? {
          fast: { model: 'opencode/deepseek-v4.1-flash-free', costRatio: 1 },
          medium: { model: 'github-copilot/gpt-4o', costRatio: 2 },
          heavy: { model: 'github-copilot/gpt-4o', costRatio: 2 },
        }
      : null,
  );
  const text = JSON.stringify(
    {
      presets: plan.presets,
      fallback: { presets: plan.fallbackPresets },
    },
    null,
    2,
  );
  const errors = validateCandidate({
    text,
    plan,
    catalog: familyCatalog,
    mergedPresets: familyMergedPresets,
  });
  assert.ok(errors.some(e => /provider/i.test(e)));
});
