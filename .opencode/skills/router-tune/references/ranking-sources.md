# Ranking sources and refresh

`profile.mjs refresh` fetches the live OpenCode catalog and re-scores every catalog model through the
same matrix used by selection (`rank` 0-99, focus weights `ui`/`general`/`backend`, `notes`, `updated`).
It writes a dated snapshot to `<repo>/.opencode/router-profiles/ranking-<YYYYMMDD-HHmmss>.json`. Nothing
is written outside `<repo>/.opencode/router-profiles/` and the skill never writes `~/.config/opencode/`.

The snapshot also keeps a truthful multi-dimensional capability profile for every catalog model (see
[Capability profile](#capability-profile)). `rank` and focus flags stay a relative 0-99 / 0-1 scale for
selection; capability values are absolute sourced measurements with `null` for unknowns.

No API keys are required. `HF_TOKEN` is optional and only sent as a bearer token for LMArena's
Hugging Face datasets-server requests.

## Sources

### LMArena Code/WebDev Arena (`webdev` config, overall only)

- Dataset `lmarena-ai/leaderboard-dataset`, queried through the HF datasets-server rows API with a
  server-side `where` filter so only `overall` rows are paged:
  `GET https://datasets-server.huggingface.co/rows?dataset=lmarena-ai%2Fleaderboard-dataset&config=webdev&split=latest&where=%22category%22%3D%27overall%27&offset=<n>&length=100`.
  URLs are built with `URLSearchParams`. Only the `webdev` config is fetched; no extra category rows
  are requested by default.
- Pagination uses `length=100`, stops when a page returns fewer than 100 rows (or 0), with a 500-page
  safety bound. Requests within the config are paced (default 1500 ms between requests; injectable
  `sleepImpl`/`pageDelayMs`).
- Requests retry on HTTP 408, 429 and 5xx plus thrown network errors, up to 6 additional attempts. A
  numeric or HTTP-date `Retry-After` header is honoured, clamped to 60 s; otherwise the delay is
  exponential `min(60000, 2000 * 2^(attempt-1))` ms with no jitter. Exhausted retries fail the config
  with an informative error (`HTTP 429 at offset 0 after 7 attempts`) and record it as
  `status: "error"`.
- Rows are parsed into `{ modelName, organization, rating, rank, category, publishDate }` (rating is
  `row.rating`, falling back to `row.score`; `publishDate` is `leaderboard_publish_date`) and deduped
  by `modelName|category`. The config `publishDate` is the first item's `publishDate`, falling back to
  the first row's `leaderboard_publish_date`, then `null`.
- Fetch status is `ok` when every config succeeds, `partial` when only some succeed (with a single
  config, `ok` or `error`); failed configs keep `status: "error"`, `items: []` and an `error` message,
  and their warning is recorded.
- Role: the `webdev` overall `rating` is the LMArena family raw score (rank + blending), the `ui` focus
  signal, and the `lmarena-rating` capability metric (`webdev.overall`, used for `frontend`,
  `backend` fallback and `ui`).

### LiveBench 2.0

- CSV endpoint: `GET https://livebench.ai/data/<releaseDate>/table.csv`.
- Release discovery: fetch `https://livebench.ai/` HTML, find the `src` matching
  `static/js/main*.js`, fetch that main script, extract every `20\d{6}` date token and take the
  largest. Any failure (home page, script, missing date token, network error) falls back to release
  date `20261106`. The known fallback releases are `20261014`, `20261025` and `20261106`.
- CSV parsing reads the first non-empty line as a header, finds the `model` column and the metric
  columns `long_agentic`, `reasoning`, `coding`, `browser`, `data_analysis`, `research` and `design`.
  Each item is `{ slug, longAgentic, reasoning, coding, browser, dataAnalysis, research, design }`,
  where `slug` is the normalised model name (`normaliseModelSlug`: lowercase, provider prefix before
  the last `/` stripped, parenthesised qualifiers removed, non-alphanumeric runs collapsed to `-`).
  Rows with no metric values are skipped.
- Status is `ok`, or `error` with `items: []` and an `error` message on a non-OK HTTP response, an
  empty parse or a thrown failure. The snapshot records `releaseDate`, `fetchedAt` and item count.

### BenchLM

- Primary endpoint: `GET https://benchlm.ai/api/data/leaderboard` (JSON). A payload without a
  `models` array is an error. Each entry supplies `name` (`model` or `name`), normalised `slug`
  (from `name` falling back to `slug`), `categoryScores.coding`, `categoryScores.agentic`
  (falling back to `long_agentic`, then `agentic_coding`), `categoryScores.reasoning`,
  `overallScore`/`overall_score` and `evidenceStatus`/`evidence_status`.
- Secondary endpoint: `GET https://benchlm.ai/md/coding.md` (markdown). Table rows of the form
  `| N | [Name](/models/<slug>) | ... | <score> |` are parsed into `{ name, slug, coding }` and
  appended only for slugs not already returned by the API (those rows have `agentic`, `reasoning`,
  `overall` and `evidenceStatus` set to `null`). A markdown failure adds a warning and does not fail
  the source.
- Attribution: "Data from BenchLM.ai" — recorded as `attribution` in the snapshot source entry and
  `inputs.benchlm`, and BenchLM data is provided under CC BY-NC 4.0.
- Status is `ok`, or `error` with an `error` message and the attribution when the API fails.
- Role: BenchLM family raw score (fallback when LiveBench has no composite for a catalog id), `backend`
  focus signal via coding, and `benchlm-score` capability metrics (`composite`, `coding`,
  `reasoning`, `agentic`).

### SWE-bench Multilingual (llm-stats.com)

- Endpoint: `GET https://llm-stats.com/benchmarks/swe-bench-multilingual` (HTML).
- The parser scans `<tr>` rows that contain a `/models/<slug>` link and a numeric `<button>` score,
  producing `{ slug, name, score }` (0-1 resolve score, taken as-is; deduped by slug). HTML entities are
  decoded and tags stripped for the model name.
- Status is `ok`, or `error` with `items: []` and an `error` message on a non-OK HTTP response, an empty
  parse or a thrown failure.
- Role: its own rank family `swebench-multilingual`, a `backend` focus signal, and the first-priority
  `backend` capability metric (`scale: "swebench-resolve"`, `metric: "resolve"`).

## Matching

Source records are matched to catalog model ids by normalised exact match. `normaliseId` lowercases,
strips a provider prefix (text before the last `/`), removes parenthesised qualifiers, collapses
non-alphanumeric runs to `-` and trims leading/trailing `-`. Catalog `id` and `name` are indexed;
source keys are:

- LMArena: `modelName`.
- LiveBench: `slug`.
- BenchLM: `slug` and `name`.
- SWE-bench Multilingual: `slug` and `name`.

Exact key matches are tried first. If none match, a conservative suffix-tolerant pass retries after
stripping a trailing date or version stamp (`-YYYY-MM-DD`, `-YYYYMMDD`, or `-vN`) from both sides. A
record that matches more than one catalog id is ambiguous and is skipped with a warning
(`<source> record <name> matches multiple catalog models (...); skipped`). Models matched from several
providers share one catalog id row (ranking is by model id).

When several records for one source match the same catalog id, candidates are ordered by finite score
descending (nulls last) — LMArena `rating`; LiveBench composite; BenchLM composite; SWE `score` — then
by `modelName`/`slug`/`name` ascending (`localeCompare`), and the first is selected. LMArena candidates
must have a finite rating; LiveBench/BenchLM candidates must have a finite composite; SWE candidates
must have a finite score.

## Formulas

### Family raw scores and 0-99 normalisation

Three rank families exist:

- **`lmarena`** — raw value is the matched LMArena `webdev` `rating`.
- **`livebench-benchlm`** — LiveBench and BenchLM share one rank family. LiveBench composite is the
  mean of the finite values among `coding`, `design`, `longAgentic`, `reasoning`; BenchLM composite is
  the mean of the finite values among `coding`, `agentic`, `reasoning` (a markdown-only row has coding
  only, so its composite equals coding). For each catalog id, LiveBench wins when both sources have a
  finite composite; otherwise BenchLM is used. The supplier (`livebench` or `benchlm`) is recorded and
  becomes the single-source `basis` when this is the only family.
- **`swebench-multilingual`** — raw value is the matched SWE-bench Multilingual resolve `score`.

Each family's raw values are converted with the positional percentile map (`percentileMap`): models
with a finite raw value are sorted descending (ties by id ascending); with 1-based `position` and `N`
matched models, `rank = clamp(round(99 * (N - position + 1) / N), 1, 99)`. The top value maps to 99 and
the bottom to 1; `0` stays reserved for "unusable", so measured ranks are clamped to 1..99.

### Blend and basis

For each catalog model, collect one normalised component per available family. When at least one
family is available, the final `rank` is the equal-weight mean of the available components with
renormalisation over the available families:
`rank = clamp(round(mean(component values)), 1, 99)`. A model missing a family is scored only from the
families it has.

`basis` records how the row was ranked:

- `"blended"` when two or more families contributed.
- `"lmarena-webdev"` when only the LMArena family contributed.
- `"livebench"` or `"benchlm"` when only `livebench-benchlm` contributed, named after its supplier.
- `"swebench-multilingual"` when only SWE-bench Multilingual contributed.
- Fallbacks: `"agent-overlay"` (overlay row with `rank` 0..99) and `"bundled"` (bundled
  `quality-ranking.md` row).
- No basis means unranked: the id is listed in `unranked`, has no row, ranks `-1` and is never
  selected.

Row `sources` accumulates the contributing source names (`lmarena`, `livebench`, `benchlm`,
`swebench-multilingual`) plus any source that supplied a carried focus flag or fallback rank
(`agent-overlay`, `bundled`). Row `notes` records `blended: <family> <value>, ...` or
`<family> <value>`, or the overlay notes / `agent-scored`, or `carried from bundled table`, plus any
`<flag> carried from agent-overlay` / `<flag> carried from bundled` notes.

### Focus flags (0/1)

Top quartile membership is computed per signal over models with a positive finite value: sort
descending (ties by id ascending) and take the top `max(1, ceil(N * 0.25))` models. Flags are resolved
per model and per field, so a fallback for one field does not change the others.

- `ui`: measured when the model has a positive normalised LMArena webdev score; the flag is `1` when
  it is in the LMArena webdev top quartile, otherwise `0`. When measured, `lmarena` is added to row
  `sources`. When not measured, carry from agent overlay, then bundled, then `0`.
- `backend`: the backend signal is the mean of the available normalised parts among (a) the
  normalised SWE-bench Multilingual score, (b) LiveBench coding percentile (positional percentile map
  over LiveBench items with a finite `coding` value), and (c) BenchLM coding percentile (same over
  BenchLM items with a finite `coding` value). A model with at least one part is measured and gets `1`
  when it is in the top quartile of backend signal values, otherwise `0`; the contributing sources are
  added to row `sources`. With no part, carry from agent overlay, then bundled, then `0`.
- `general`: measured when the model has a ranked blended/measured value (`finalRankById`); the flag is
  `1` when it is in the top quartile of blended rank values, otherwise `0`. Models ranked only by the
  overlay or bundled table are not measured for this flag and carry from agent overlay, then bundled,
  then `0`.

Carrying checks the agent overlay row first: a boolean or numeric `ui`/`general`/`backend` value is
used (`true` -> 1, `false` -> 0, numeric as-is), adding `agent-overlay` to `sources` and the note
`<flag> carried from agent-overlay`; otherwise the bundled row's `focusWeights` finite value is used,
adding `bundled` and `<flag> carried from bundled`; otherwise the flag is `0`. A model's row can
therefore take one focus flag from a source that did not supply its rank.

The existing `image/png` UI bonus in `rank.mjs` is unchanged.

## Snapshot schema

Top-level fields: `version` (1), `fetchedAt`, `measured` (true when at least one measured source has
usable items: LMArena webdev ratings, LiveBench composites, BenchLM composites or SWE scores),
`offline`, `catalogPath`, `catalogSha256`, `overlaySha256`, `sources`, `inputs`, `capabilities`, `rows`,
`unranked`, `warnings`. Snapshot validation requires `version: 1`, rows with unique ids, integer
`rank` 0..99 and finite numeric `focusWeights`, a duplicate-free `unranked` array disjoint from row ids,
`measured`/`offline` booleans, date `fetchedAt`, and `sources`/`inputs` objects.

`sources` entries:

```json
[
  {
    "name": "lmarena",
    "status": "ok",
    "configs": { "webdev": { "status": "ok", "publishDate": "2026-12-10" } },
    "fetchedAt": "2026-12-15T10:00:00.000Z"
  },
  {
    "name": "livebench",
    "status": "ok",
    "releaseDate": "20261106",
    "fetchedAt": "2026-12-15T10:00:00.000Z",
    "items": 120
  },
  {
    "name": "benchlm",
    "status": "ok",
    "fetchedAt": "2026-12-15T10:00:00.000Z",
    "items": 80,
    "attribution": "Data from BenchLM.ai"
  },
  {
    "name": "swebench-multilingual",
    "status": "ok",
    "fetchedAt": "2026-12-15T10:00:00.000Z",
    "items": 45
  },
  { "name": "agent-overlay", "status": "ok", "items": 2 },
  { "name": "bundled", "status": "ok", "items": 40 }
]
```

External source statuses are `ok`, `partial` or `error`; the `benchlm` entry may also carry a
`warnings` array when the API succeeded but the markdown supplement failed. `agent-overlay` is `ok`
when an overlay file was loaded, otherwise `skipped`; `bundled` is always `ok`. In offline rebuilds a
measured source without prior inputs is recorded as `skipped`.

`inputs` stores the compact source payloads used for offline recomputation:

```json
{
  "lmarena": { "status": "ok", "fetchedAt": "2026-12-15T10:00:00.000Z", "configs": { "webdev": { "...": "..." } } },
  "livebench": { "status": "ok", "fetchedAt": "2026-12-15T10:00:00.000Z", "releaseDate": "20261106", "items": [] },
  "benchlm": { "status": "ok", "fetchedAt": "2026-12-15T10:00:00.000Z", "items": [], "attribution": "Data from BenchLM.ai" },
  "swebenchMultilingual": { "status": "ok", "fetchedAt": "2026-12-15T10:00:00.000Z", "items": [] }
}
```

## Capability profile

Every snapshot contains `capabilities`: an object keyed by catalog model id (unique across providers)
covering every catalog model, including unranked ones. Each entry is:

```json
{
  "id": "some-model",
  "name": "Some Model",
  "provider": "opencode-go",
  "facts": {
    "context": 128000,
    "tools": true,
    "reasoning": true,
    "reasoningEffort": ["low", "high"],
    "structuredOutput": true,
    "modalities": { "input": ["text"], "output": ["text"] },
    "openWeights": false,
    "knowledge": "2026-01",
    "family": "some-family",
    "training": false,
    "trainingKnown": true,
    "zdr": true,
    "limitedRegions": false,
    "releaseDate": "2026-11-01",
    "price": { "inUsd": 0.5, "outUsd": 1.5, "blendUsd": 1.25 }
  },
  "scores": {
    "general": {
      "value": 75,
      "scale": "livebench-score",
      "percentile": 100,
      "source": "livebench",
      "metric": "composite",
      "date": "2026-12-15",
      "confidence": "measured"
    },
    "backend": null
  }
}
```

- Dimensions: `general`, `reasoning`, `backend`, `frontend`, `multimodal`, `agentic`.
- A score is either `null` (unknown / no matching source, or a non-positive source value) or a metric
  object: `value` (finite positive number), `scale` (`livebench-score`, `benchlm-score`,
  `swebench-resolve` or `lmarena-rating`), `percentile` (integer 0-100), `source` (`livebench`,
  `benchlm`, `swebench-multilingual` or `lmarena`), `metric` (source metric name, `composite`,
  `resolve` or `webdev.overall` etc.), `date` (ISO date or `null`) and `confidence: "measured"`.
  Unknown is never encoded as `0` or `NaN`.
- Source mapping (primary -> fallback), where LiveBench composite = mean of finite
  `coding`/`design`/`longAgentic`/`reasoning` and BenchLM composite = mean of finite
  `coding`/`agentic`/`reasoning`:
  - `general`: LiveBench composite (`metric: "composite"`) -> BenchLM composite
    (`metric: "composite"`).
  - `reasoning`: LiveBench `reasoning` -> BenchLM `reasoning`.
  - `backend`: SWE-bench Multilingual score (`metric: "resolve"`, `scale: "swebench-resolve"`) ->
    LiveBench `coding` -> BenchLM `coding` -> LMArena `webdev` overall rating
    (`metric: "webdev.overall"`, `scale: "lmarena-rating"`).
  - `frontend`: LMArena `webdev` overall rating -> `null`.
  - `multimodal`: always `null` (modality support is factual in `facts.modalities`; no measured source
    maps here).
  - `agentic`: LiveBench `longAgentic` (`metric: "long_agentic"`) -> BenchLM `agentic`
    (`metric: "agentic"`).
- Percentile is computed per source+metric pair (`source|metric`) among catalog models that have that
  candidate value: `round(100 * count(v <= value) / N)`, so the top value is 100. Different scales and
  metrics are never mixed in one percentile population.
- Dates: LMArena uses the `webdev` config's `publishDate` date, falling back to the LMArena `fetchedAt`
  date; LiveBench uses its `fetchedAt` date, falling back to its `releaseDate` date; BenchLM and
  SWE-bench Multilingual use their `fetchedAt` date. Dates are ISO `YYYY-MM-DD` or `null`.
- `validateSnapshot` treats `capabilities` as optional for older snapshots, but when present requires a
  plain object whose score values are `null` or finite-number-bearing metric objects.

## Precedence

For `rank` per model id: measured external families (blended across `lmarena`, `livebench-benchlm` and
`swebench-multilingual`) -> agent overlay -> bundled `quality-ranking.md` row -> unranked (`-1`,
listed in `unranked` and warnings, never selected). The overlay may also supply any missing focus flag
for a ranked model; its `rank` is ignored when a measured rank exists.

## Agent overlay

File: `<repo>/.opencode/router-profiles/ranking-overlay.json`

```json
{
  "rows": [
    { "id": "some-model", "rank": 72, "ui": 1, "general": 0, "backend": 0, "notes": "why" }
  ]
}
```

`rank` is 0-99 (same relative scale as the matrix); `ui`, `general`, `backend` are 0 or 1 (booleans
are also accepted and normalised to 0/1). The agent writes this only after seeing models listed as
unranked by `refresh`; scoring them is optional and the user must be told which models remain unranked
and excluded.

## Freshness and files

- Snapshots: `<repo>/.opencode/router-profiles/ranking-<stamp>.json` (temp file then rename). The
  snapshot includes the per-model `capabilities` profile.
- Overlay: `<repo>/.opencode/router-profiles/ranking-overlay.json`.
- Catalog snapshots: `<repo>/.opencode/router-profiles/catalog-<stamp>.json`. Normalized catalog models
  keep extra raw metadata (`outputModalities`, `reasoningEffort`, `structuredOutput`, `openWeights`,
  `knowledge`, `family`) with safe defaults for older cached catalogs.
- Source payloads are kept compactly in the snapshot (`inputs.lmarena`, `inputs.livebench`,
  `inputs.benchlm`, `inputs.swebenchMultilingual`) so `refresh --offline` can recompute without network
  access.
- `refresh` without `--force` skips (`skipped: true`, exit `0`) when the latest snapshot is measured,
  not offline, at most 24 h old, has the same catalog sha256 as the latest cached catalog (whose
  recomputed sha matches), and has the same `overlaySha256` as the current overlay file. `--force`
  bypasses this check.
- `refresh --offline` makes no network calls: it loads the latest cached catalog (exiting `3` with
  `no cached catalog for offline refresh; run profile.mjs refresh online first` when none exists) and
  reuses the measured source payloads from the previous snapshot's `inputs` (missing inputs become
  `status: "skipped"`). The rebuild keeps the previous snapshot's `fetchedAt` (so row `updated` stays
  that date) and sets `offline: true`, so it never resets freshness; it re-scores against the current
  bundled table and current overlay file.
- `plan` accepts a snapshot only when it is measured and its `fetchedAt` is at most 24 h old. Offline
  rebuilds keep the original `fetchedAt` and set `offline: true`. `plan --offline` also accepts a
  snapshot up to 7 days old, or the bundled table when no snapshot exists. `plan` pins the ranking
  source path and sha256; `apply` refuses if the ranking changed since the plan was made.
- `profile.mjs capabilities` reads the latest ranking snapshot (fails with exit `3` when missing,
  older than 24 h, or invalid) and prints the table (columns `rank`, `model id`, `capabilities`,
  `context`, `go limit`) or `--json` structured output. The `capabilities` column lists only the
  dimensions the model has a measured score for, labelled `FE`, `BE`, `Gen`, `Reasoning`,
  `Multimodal`, `Agentic` in that order and comma-separated, or `-` when no dimension is measured.
  Because LiveBench scores, BenchLM scores, SWE-bench resolve scores and LMArena ratings are
  different scales, sorting (`--sort <dimension>`) is by `percentile` descending (unmeasured rows
  last), then by `value` descending only within the same scale, then by scale preference
  `livebench-score`, `benchlm-score`, `swebench-resolve`, `lmarena-rating`, then id ascending. The
  final `go limit` column shows the OpenCode Go plan limit (Go plan, not Go Plus) from
  `lib/go-limits.mjs`: estimated requests per 5 hours and monthly usage, e.g. `4,300/5h · $20/mo`,
  `∞` for limited-time models, `-` for models without a listed limit.
- Unranked models are reported in `refresh` and `plan` output and listed in warnings; they rank `-1`
  and are never selected.
