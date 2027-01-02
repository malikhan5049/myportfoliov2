---
name: router-tune
description: Use when tuning, comparing or reverting the current repository's OpenCode model-router preset by cost and quality.
---

# Router Tune

Generate a cost-targeted model-router preset for the repository you are working in (or, with an
explicit `--scope global|both`, the global OpenCode config), switch to it, and switch back. Writes
default to the repository; global writes happen only when explicitly requested.

This skill is OpenCode-specific on purpose: it reads provider-scoped OpenCode model catalogs
(`opencode-go`, `opencode`, `github-copilot`) and writes the model-router plugin's override file.

## When to use

- "make the router cheaper" or "squeeze more quality out of the same cost"
- "I want the best UI/UX models", "worth +N% for this repo"
- "renewal is close and I still have quota"
- "show me the profiles I made" or "revert the router"

Do not use it to change `rules`, `taskPatterns`, `tierCaps`, enforcement, or routing modes.

## User-mandated ranking preferences

These rules override the generic output guidance below whenever this skill ranks or prints models:

- **Provider-scoped ranking lists.** Every ranking or model list is scoped to one provider.
  - **`opencode-go`** keeps its mandated columns in order:
    `Rank | Model ID | Capabilities | Context | Go limit`.
  - **`opencode`** uses the existing OpenCode catalog source with a `Cost` column instead of
    `Go limit`: `Rank | Model ID | Capabilities | Context | Cost`.
  - **`github-copilot`** fetches the public `https://models.dev/api.json` `github-copilot.models`
    section and joins the selectable models from the local `opencode models` probe
    (`github-copilot/<id>`), with columns
    `Rank | Model ID | Capabilities | Context | Copilot cost`.
  - **Excluded for every provider:** `auto` models, unavailable models, unranked models,
    deprecated/retired models, unknown-cost models, and models without tool support.
  - `Rank` is the snapshot's blended `rank` (0–99), sorted descending by default; unranked models
    show `-`.
  - `Capabilities` is a comma-separated list of only the dimensions the model has a measured score
    for, in this order: `FE` (frontend), `BE` (backend), `Gen` (general), `Reasoning` (reasoning),
    `Multimodal` (multimodal), `Agentic` (agentic), e.g. `FE, BE, Gen, Reasoning, Agentic` or
    `BE, Gen, Reasoning, Agentic`. Unmeasured dimensions are omitted, never shown as `-` placeholders
    inside the list; when no dimension is measured, show `-`.
  - `Go limit` must show **per week and per month**: include the published per-5h value and monthly
    allocation plus the derived weekly estimate `round(requestsPer5h × 33.6)` labelled as an
    estimate, e.g. `≈1,454,880/wk (43,300/5h) · $100/mo`; limited-time models use `∞`; unknown `-`.
  - `Copilot cost` shows the blended token-price proxy; Copilot has no published monthly quota, so
    no Go limit or burn is shown.
- **Once-daily ranking.** Rank/refresh models at most **once per day**. The ranking snapshot (v2) is
  shared across providers by model ID and carries no provider-specific catalog facts. Later
  invocations that day reuse the cached snapshot and do not re-rank, even when the catalog or
  `.opencode/router-profiles/ranking-overlay.json` changed mid-day. Only re-rank when the user
  explicitly asks to rerank, using `refresh --force`.

## The cost rule

Every choice is priced, not guessed.

- A model's cost is `blend = 0.25 * input + 0.75 * output` USD per 1M tokens, from the live catalog.
- The baseline is the current model of the named tier in the active preset.
- The ceiling is `blend(baseline) * (1 + pct / 100)`; `pct` is clamped to `0..500`.
- A candidate must be cheaper than or equal to the ceiling **and** rank strictly above the baseline.
  When nothing qualifies, no preset is written and the next real upgrades are shown with their true
  percentage. Never present a placeholder as an upgrade.
- `pct 0` means "best model at or below today's price".

On a Go subscription the price is a proxy for quota burn, so the plan shows both the blended price and
the percentage of the monthly allowance it consumes. `opencode-go` retains Go quota, burn and
5h/week/month figures.

`github-copilot` has no published monthly quota or Go limit: it uses the same blended token-price
proxy (`0.25 * input + 0.75 * output`) and its allowance and burn are `null` (unavailable). GitHub
Copilot moved to usage-based billing on 2026-06-01; legacy premium-request multipliers are not
modeled.

## How to run it

From the repository root, using the skill's own scripts:

```
node .opencode/skills/router-tune/scripts/profile.mjs refresh [--provider <id>] [--offline] [--force] --json
node .opencode/skills/router-tune/scripts/profile.mjs catalog [--provider <id>] [--offline]
node .opencode/skills/router-tune/scripts/profile.mjs plan "ui worth +30%" --tier medium [--provider <id>] --json
node .opencode/skills/router-tune/scripts/profile.mjs apply --from-plan <hash> [--scope repo|global|both]
node .opencode/skills/router-tune/scripts/profile.mjs family --provider github-copilot [--prefix mycopilot] [--scope repo|global|both] [--offline]
node .opencode/skills/router-tune/scripts/profile.mjs status [--scope repo|global|both]
node .opencode/skills/router-tune/scripts/profile.mjs capabilities [--provider <id>] [--json] [--sort general]
node .opencode/skills/router-tune/scripts/profile.mjs list
node .opencode/skills/router-tune/scripts/profile.mjs revert [preset] [--scope repo|global|both]
```

`capabilities` prints a table for every catalog model of the selected provider (default
`opencode-go`) from the latest ranking snapshot. Columns depend on the provider:
`opencode-go` → `Rank | Model ID | Capabilities | Context | Go limit`;
`github-copilot` → `Rank | Model ID | Capabilities | Context | Copilot cost` (no Go limit or burn);
`opencode` → `Rank | Model ID | Capabilities | Context | Cost`. `Capabilities` lists only the
dimensions the model has a measured score for, in the order `FE` (frontend), `BE` (backend), `Gen`
(general), `Reasoning` (reasoning), `Multimodal` (multimodal), `Agentic` (agentic), comma-separated,
e.g. `FE, BE, Gen, Reasoning, Agentic`; unmeasured dimensions are omitted and models with no measured
dimension show `-`. `Rank` is the snapshot blended `rank`, sorted descending by default; `Context` is
the model's context window; `Go limit` is the OpenCode Go plan limit (Go plan, published requests per
5 hours and monthly usage plus a derived weekly estimate, e.g. `≈3,293/wk (98/5h) · $15/mo` or
`≈1,454,880/wk (43,300/5h) · $100/mo`; `∞` for limited-time models and `-` for models without a Go
plan limit). `Copilot cost` is the blended token-price proxy; Copilot publishes no monthly quota.
Use `--json` for the structured object (filtered to the selected provider, each entry carrying
`rank`, a number or `null`, and full capability profiles) and `--sort <dimension>` (default `rank`,
or `general`, `backend`, `frontend`, `multimodal`, `reasoning`, `agentic`) to order rows. Sorting is
percentile-first across scales; each ranking snapshot carries a per-model `capabilities` profile
with sourced values, percentiles and `null` for unknown dimensions — unknown is never reported as 0.
Profiles cover unranked catalog models too; facts retain modalities (input/output), context, price,
reasoning effort, structured output, open weights, knowledge and family metadata.

### Refresh before every request

On **every** use of this skill — `plan`, `apply`, `status`, `list`, `revert`, comparisons, or
answering any router question — the first action is:

```
node .opencode/skills/router-tune/scripts/profile.mjs refresh --json
```

`refresh` is day-aware and provider-scoped. `opencode-go` and `opencode` keep the existing OpenCode
catalog sources. `github-copilot` fetches the public `https://models.dev/api.json`
`github-copilot.models` section and joins selectable models from the local `opencode models` probe
(`github-copilot/<id>`); `auto`, unavailable, unranked, deprecated/retired, unknown-cost and
tool-less models are excluded, and a probe failure fails closed. Provider catalogs are stored per
provider as `.opencode/router-profiles/catalog-<provider>-<stamp>.json`. The ranking snapshot (v2) is
shared once-daily across providers by model ID and carries no provider-specific catalog facts. It
fetches current prices and re-ranks every model through the same quality/focus matrix using dated
external sources — LMArena's public Code/WebDev Arena (`webdev` config, overall rows only) through
the Hugging Face datasets-server, LiveBench 2.0, BenchLM and SWE-bench Multilingual — plus
`.opencode/router-profiles/ranking-overlay.json` when present. No API keys are required; `HF_TOKEN`
is optional and only authenticates LMArena dataset requests. It refreshes only when the latest
measured online ranking snapshot is older than 24 hours, is missing, offline or unmeasured; mid-day
changes to the catalog or overlay do **not** trigger a rerank within that window. Within the rolling
24-hour window it makes no network calls, exits `0`, and prints `skipped: true` with the cached
metadata (`fetchedAt`, `ageHours`, `catalogPath`, `snapshotPath`, `rankingSha256`). Only pass
`--force` when the user explicitly asks to rerank; it forces a live refresh even when the cached
snapshot is fresh and incorporates current catalog/overlay changes. `--offline` makes no network
calls: it reuses the latest cached catalog (cached availability only) and the source payloads stored
in the previous snapshot (`inputs`), preserving the original `fetchedAt` and marking the snapshot
`offline: true`; it exits `3` when no cached catalog exists. `plan` refuses a missing or stale
ranking; `--offline` accepts a cached ranking up to 7 days old, or the bundled table when no snapshot
exists.

If `refresh` exits `3` or the catalog or ranking cannot be fetched or validated, report the failure to
the user and stop: do not answer the request using stale data unless the user explicitly chooses
`--offline`.

If `refresh` or `plan` reports unranked models, tell the user which models were left unranked and
excluded: they rank `-1` and are never selected. Optionally score them yourself against the same matrix
(`rank` 0-99, `ui`/`general`/`backend` 0/1, `notes`) in
`.opencode/router-profiles/ranking-overlay.json`, then run `refresh --force` to rerank with the
overlay.

`plan` writes a pending plan and prints a hash; it never edits the override file. Show the plan to the
user, then `apply` with exactly that hash. `apply` refuses a stale plan, a ranking that changed since
the plan was made, or a catalog that moved since the plan was made. `apply --from-plan <hash>` must
use the scope pinned in the plan; a family `apply` supports `repo`, `global` and `both`.

## Presets

Four presets only: `mycopilot-fe-mid`, `mycopilot-fe-top`, `mycopilot-ms-mid`, `mycopilot-ms-top`
(no base variant). Each preset selects from its provider-scoped catalog under these rules:

- **Eligible:** selectable, ranked, non-deprecated, non-`auto`, known finite blend price, tool
  support, context window ≥ 128000, and not training on your request data.
- **fast:** the cheapest eligible model.
- **medium:** the best focus-weighted rank within 2x fast's price (else fast).
- **mid heavy:** the best rank strictly better than medium within 5x fast's price (else medium).
- **top heavy:** the best overall eligible model.
- `costRatio` 1/2/2 and `steps` 30/60/120.
- Metadata is copied from the matching `myopencode` template when present; a `variant` is never
  invented.

Full fallback chains (the plugin's 2.17 fallback is advisory prompt guidance only, provider-keyed and
non-recursive):

```
mycopilot-fe-top -> myopencode-fe-top -> myopencode-fe-base -> myopencode-quota-fallback
mycopilot-fe-mid -> myopencode-fe-mid -> myopencode-fe-base -> myopencode-quota-fallback
mycopilot-ms-top -> myopencode-ms-top -> myopencode-ms-base -> myopencode-quota-fallback
mycopilot-ms-mid -> myopencode-ms-mid -> myopencode-ms-base -> myopencode-quota-fallback
```

## Write scope and the cross-repo hazard

Writes default to the repository (`--scope repo`):
`.opencode/opencode-model-router.overrides.jsonc`. Global writes happen only with an explicit
`--scope global` or `--scope both`:

- global override: `~/.config/opencode/opencode-model-router.overrides.jsonc`, where managed markers
  are inserted while preserving hand-written bytes;
- global bookkeeping: `~/.config/opencode/router-tune/{baseline,versions}`;
- lock: `~/.config/opencode/.router-tune.lock`.

A preset name that conflicts outside the managed regions is rejected. `--scope both` rolls back all
targets when either write fails. Writes never change `activePreset`, routing modes, enforcement,
`tierCaps`, `rules` or `taskPatterns`.

Activate the written preset with the printed commands, in this order:

1. `/router-reload`
2. `/preset <name>`
3. `/router models` to confirm

`/preset` writes the **global** state file, so a repo-only preset stays selected in every other
repository, where it does not exist. The plugin then drops that repository's entire override layer with
no error, and routing silently falls back to defaults. Always give the user both commands:

```
/preset mycopilot-fe-top   # while working here
/preset myopencode-mix     # when you leave this repo
```

Run `status` (optional `--scope repo|global|both`) before claiming a profile is active. It reports
`ok`, `warn` (a `budget` or `quality` mode is overriding the preset), or `hazard` (the global
`activePreset` is not defined here).

## What it will never do

- Write under `~/.config/opencode/` unless the user explicitly asks for `--scope global` or
  `--scope both`; it never touches the state file.
- Change `activePreset`, routing modes, enforcement, `tierCaps`, `rules` or `taskPatterns`.
- Touch hand-written text outside its managed regions; a write that would is rejected and rolled
  back.
- Invent a `variant` or `effort` value; it copies the style the matching `myopencode` template or
  baseline tier already used.
- Select a model the catalog explicitly marks as training on your request data. Models whose provider
  does not publish a training flag, such as `opencode`, stay eligible.
- Pick a model that is absent from the catalog, lacks tool support, or has a smaller context window
  than 128000 tokens.

## Reverting

`revert` restores the captured baseline override file for the selected scope (default `repo`), and
refuses while the global state names the preset being removed. Repository changes are kept under
`.opencode/router-profiles/versions/`, global bookkeeping under `~/.config/opencode/router-tune/`;
`list` is repo-local only.

Add `.opencode/router-profiles/` to the repository's `.gitignore`. The override file itself is the
artifact worth committing.
