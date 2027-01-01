# Router Tune Copilot Provider Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extend `router-tune` to fetch and rank selectable GitHub Copilot models with usage-based token-price proxy costing, generate four `mycopilot-{fe,ms}-{mid,top}` presets with full `myopencode` fallback chains, and safely write them to both repo-local and global model-router override files.

**Architecture:** Introduce a provider adapter layer with per-provider catalog snapshots while keeping the once-daily model-quality ranking shared by model ID. A new `family` command builds four presets from the Copilot catalog and the matching `myopencode` templates; a dual-scope managed-region writer applies them atomically to the repo and global JSONC override files.

**Tech Stack:** Node ESM (`.mjs`), `node:test`, existing JSONC/managed-region helpers, injected `fetch`/CLI batch dependencies, no new npm dependencies.

**Spec:** https://github.com/malikhan5049/myportfoliov2/issues/131

## Global Constraints

- No credentials or secrets are read, printed, logged, or committed; Copilot metadata comes from public `https://models.dev/api.json` and selectable model IDs from the local `opencode models` CLI.
- Ranking refresh stays once-per-day unless `--force`; live catalogs/costs are never hardcoded model IDs.
- Never invent a `variant`/`effort`; copy preset metadata only from an existing matching `myopencode-*` preset when present.
- `opencode-go` planning, ranking output and existing tests remain behavior-compatible.
- `github-copilot` uses blended token-price proxy cost only; allowance/burn is `null` / unavailable, never a fabricated Go quota.
- Plugin 2.17 fallback is prompt-text guidance only, does not recurse; each preset lists its full remaining chain.
- Only four Copilot presets exist: `mycopilot-fe-mid`, `mycopilot-fe-top`, `mycopilot-ms-mid`, `mycopilot-ms-top` (no `base`).
- Default write scope stays `repo`; global writes require explicit `--scope global` or `--scope both`. Never change `activePreset`, modes, enforcement, rules or task patterns.
- No application code, JDL or generated entity layers are changed.

## Review Focus

- `opencode models` fails, times out or returns no Copilot models: refresh must fail clearly rather than generating presets from models.dev models the local OpenCode setup cannot select.
- A global override has no router-tune markers, comments, trailing commas or CRLF: marker insertion must preserve all text outside managed regions byte-for-byte and reject unparseable/ambiguous files.
- A target preset name already exists outside a managed region: apply must reject instead of overwriting hand-written presets.
- A fallback target is absent from the merged global/local presets: validation must surface a clear error before an unusable chain is written.
- A Copilot model lacks pricing, is deprecated, is `auto`, is unranked or lacks tool/context support: it must be excluded from selection; zero eligible models must fail clearly.

---

### Task 1: Provider adapter and Copilot catalog ingestion

**Files:**

- Create: `.opencode/skills/router-tune/scripts/lib/providers.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/catalog.mjs`
- Test: `.opencode/skills/router-tune/scripts/lib/providers.test.mjs`
- Fixture: `.opencode/skills/router-tune/fixtures/models-dev-copilot-sample.json`
- Fixture: `.opencode/skills/router-tune/fixtures/opencode-models-copilot.txt`

**Interfaces:**

- Consumes: existing `catalog.mjs` OpenCode normalization/`blendUsd` helpers.
- Produces: `PROVIDERS`, `getProvider(id)`, `probeOpenCodeCopilotModels({ execFileImpl, timeoutMs })`, `normalizeModelsDevCopilotCatalog(payload, { availableIds, now })`, `fetchProviderCatalog(providerId, deps)`.

- [ ] **Step 1: Write failing tests** covering: (a) models.dev fixture normalizes `tool_call`, context, token costs and `blendUsd`; (b) availability join keeps only selectable IDs and drops `auto`; (c) missing cost becomes `blendUsd: null` and is not selectable; (d) malformed `opencode models` output or empty Copilot set throws a diagnostic error.
- [ ] **Step 2: Run provider tests and confirm failure** (`node --test .opencode/skills/router-tune/scripts/lib/providers.test.mjs`) because `providers.mjs` does not exist.
- [ ] **Step 3: Implement** the provider registry with `opencode-go`/`opencode`/`github-copilot` descriptors. Copilot fetches `https://models.dev/api.json`, validates `github-copilot.models`, joins with `opencode models` lines prefixed `github-copilot/`, and normalizes to the existing catalog model shape with `monthlyUsage: null`, `training: false`, `trainingKnown: false`.
- [ ] **Step 4: Re-run provider tests**; expected PASS.
- [ ] **Step 5: Commit** `feat(router-tune): add github-copilot provider adapter`.

### Task 2: Provider-scoped catalog snapshots and shared ranking view

**Files:**

- Modify: `.opencode/skills/router-tune/scripts/lib/catalog.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/ranking-store.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/rank-refresh.mjs`
- Modify: `.opencode/skills/router-tune/scripts/profile.mjs`
- Test: `.opencode/skills/router-tune/scripts/lib/catalog.test.mjs`
- Test: `.opencode/skills/router-tune/scripts/profile.test.mjs`

**Interfaces:**

- Consumes: `fetchProviderCatalog` and registry from Task 1.
- Produces: `saveProviderCatalog(dir, providerId, catalog, { now })`, `loadLatestProviderCatalog(dir, providerId)`, ranking snapshot `version: 2` without provider-specific catalog facts, and `capabilities --provider <id>` joining latest ranking with that provider catalog.

- [ ] **Step 1: Write failing tests** for per-provider snapshot filenames/loaders, shared ranking version validation, and `capabilities --provider github-copilot` columns (`Rank | Model ID | Capabilities | Context | Copilot cost`) with no Go limit while opencode-go output stays unchanged.
- [ ] **Step 2: Run the targeted tests and confirm failure**.
- [ ] **Step 3: Implement** provider-scoped catalog storage (`catalog-<provider>-<stamp>.json`), ranking snapshot v2 validation, capabilities join/formatting, and `refresh --provider` filtering while keeping the 24h daily gate.
- [ ] **Step 4: Re-run targeted tests**; expected PASS.
- [ ] **Step 5: Commit** `feat(router-tune): store provider catalogs with shared quality ranking`.

### Task 3: Provider-aware selection and Copilot cost policy

**Files:**

- Modify: `.opencode/skills/router-tune/scripts/lib/rank.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/plan.mjs`
- Modify: `.opencode/skills/router-tune/scripts/profile.mjs`
- Test: `.opencode/skills/router-tune/scripts/lib/rank.test.mjs`
- Test: `.opencode/skills/router-tune/scripts/lib/plan.test.mjs`

**Interfaces:**

- Consumes: provider catalogs and ranking rows from Task 2.
- Produces: `selectWinner({ models, baseline, pct, focus, rows, provider, limit })`; `buildPlan` output adds `provider` and `quota: { kind, allowance, burnPct }`.

- [ ] **Step 1: Write failing tests** proving: Copilot candidates are filtered to the selected provider, `burnPct` is `null` and rendered unavailable for Copilot, OpenCode Go burn/limits still compute, and mismatched baseline provider is rejected.
- [ ] **Step 2: Run rank/plan tests and confirm failure**.
- [ ] **Step 3: Implement** provider-scoped selection (remove `PROVIDER_ORDER` dependence), provider cost policies (`go-monthly` vs `blend-proxy`), and plan rendering that never divides by a missing allowance.
- [ ] **Step 4: Re-run targeted tests**; expected PASS.
- [ ] **Step 5: Commit** `feat(router-tune): make selection and planning provider-aware`.

### Task 4: `family` command for four `mycopilot-*` presets

**Files:**

- Create: `.opencode/skills/router-tune/scripts/lib/family.mjs`
- Modify: `.opencode/skills/router-tune/scripts/profile.mjs`
- Test: `.opencode/skills/router-tune/scripts/lib/family.test.mjs`

**Interfaces:**

- Consumes: Task 1–3 provider catalog, ranking rows, focus weighting and provider policy.
- Produces: `buildFamilyPlan({ provider, prefix, scope, catalog, ranking, mergedPresets, now })` returning `{ kind: "family", provider, prefix, scope, presets, fallbackPresets, catalogSha256, rankingSha256 }`; CLI `profile.mjs family --provider github-copilot --prefix mycopilot --scope repo|global|both [--json]`.

- [ ] **Step 1: Write failing tests** for deterministic selection on a small ranked fixture: `fast` = cheapest eligible; `medium` = best focus rank within `2×` cheapest; `mid` heavy = strictly better rank within `5×` cheapest or same as medium; `top` heavy = best focus rank overall; exactly four preset names; no `variant`; fallback arrays exactly match the four chains.
- [ ] **Step 2: Run family tests and confirm failure**.
- [ ] **Step 3: Implement** eligibility (tool-capable, ranked, non-deprecated, not `auto`, known cost, context ≥ 128000), selection, preset tiers (`costRatio` fast `1` / medium+heavy `2`, steps `30/60/120`), metadata copied from matching merged `myopencode-*` tiers when present, and full fallback maps under `github-copilot` plus empty `opencode`/`opencode-go` arrays.
- [ ] **Step 4: Re-run family tests**; expected PASS.
- [ ] **Step 5: Commit** `feat(router-tune): generate mycopilot fe/ms mid and top families`.

### Task 5: Dual-scope managed-region writer, validation, status and revert

**Files:**

- Modify: `.opencode/skills/router-tune/scripts/lib/profile-file.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/repo.mjs`
- Modify: `.opencode/skills/router-tune/scripts/lib/merge.mjs`
- Modify: `.opencode/skills/router-tune/scripts/profile.mjs`
- Test: `.opencode/skills/router-tune/scripts/profile-write.test.mjs`
- Fixture: `.opencode/skills/router-tune/fixtures/overrides-global-no-markers.jsonc`

**Interfaces:**

- Consumes: family/single plans from Task 4 and merged preset config.
- Produces: `globalPaths(homeDir)`, `ensureManagedRegions(text)`, `applyPlan({ targets, plan, stamp })`, and `--scope repo|global|both` for `apply`, `status`, `revert`.

- [ ] **Step 1: Write failing tests** for: inserting managed markers into a global-style JSONC file preserves every byte outside regions; hand-written preset name conflicts reject; `--scope both` snapshots both targets and rolls back both when the global validation fails; revert refuses while the preset is active; repo/global baselines and versions live in their documented locations.
- [ ] **Step 2: Run write tests and confirm failure**.
- [ ] **Step 3: Implement** marker insertion inside `presets`/`fallback.presets`, global paths/version/baseline storage under `~/.config/opencode/router-tune/`, fixed-order locks for both scopes, family-plan validation (catalog ref exists/selectable; fallback targets exist in merged presets or same plan), atomic write with rollback, and scope-aware `status`/`revert`.
- [ ] **Step 4: Re-run write tests**; expected PASS.
- [ ] **Step 5: Commit** `feat(router-tune): write presets to repo and global overrides safely`.

### Task 6: Docs, full generated-family verification and apply

**Files:**

- Modify: `.opencode/skills/router-tune/SKILL.md`
- Modify: `.opencode/skills/router-tune/references/catalog-api.md`
- Modify: `.opencode/skills/router-tune/references/quality-ranking.md`
- Apply: `.opencode/opencode-model-router.overrides.jsonc`
- Apply: `~/.config/opencode/opencode-model-router.overrides.jsonc` (via the skill; do not hand-edit)

**Interfaces:**

- Consumes all Tasks 1–5.
- Produces documented provider-scoped workflow and applied `mycopilot-*` presets in both override files.

- [ ] **Step 1: Update documentation** for models.dev Copilot source + availability join + token-price proxy/no quota, provider-scoped capability columns, `family`/`--scope` commands, four `mycopilot` presets, full fallback chains, and the revised global-write safety contract.
- [ ] **Step 2: Run the complete router-tune test set** (`node --test` over changed `.test.mjs` files); expected all PASS.
- [ ] **Step 3: Generate and inspect the pending family plan**:
      `node .opencode/skills/router-tune/scripts/profile.mjs refresh --provider github-copilot --force --json`
      then `node .opencode/skills/router-tune/scripts/profile.mjs family --provider github-copilot --prefix mycopilot --scope both --json`.
- [ ] **Step 4: Apply the printed hash** with `profile.mjs apply --from-plan <hash>` and verify `status --scope both`; both override files contain only the four expected `mycopilot-*` presets and fallback chains, and hand-written content outside managed regions is unchanged.
- [ ] **Step 5: Verify activation guidance** (`/router-reload`, `/preset mycopilot-ms-mid`, `/router models`, restore `/preset myopencode-ms-base` when leaving) without editing global state automatically.
- [ ] **Step 6: Commit** docs and applied repo-local preset override (global file remains untracked user config).
