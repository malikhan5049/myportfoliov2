# Model quality ranking

Bundled seed/fallback ordering of model capability. Fresh rankings are generated into
`.opencode/router-profiles/ranking-<stamp>.json` by `profile.mjs refresh`, which fetches the live
provider-scoped catalogs and re-scores every catalog model from the measured sources (LMArena
Code/WebDev Arena webdev, LiveBench 2.0 + BenchLM, SWE-bench Multilingual) plus
`.opencode/router-profiles/ranking-overlay.json`; see `references/ranking-sources.md` for the sources
and formulas. The ranking snapshot (v2) is shared once-daily across `opencode-go`, `opencode` and
`github-copilot` by model ID and carries no provider-specific catalog facts; provider catalogs
(`catalog-<provider>-<stamp>.json`) supply availability and provider-scoped pricing. This table was
regenerated on 2026-12-16 from the blended new-source ranking snapshot and limited to the OpenCode Go
plan models plus free models. It serves as the bundled fallback: it is used only when no measured
source or overlay match exists for an id — for example with `plan --offline` and no snapshot.

Selection semantics are unchanged: ranks are relative within the whole catalog, `0` is unusable, and a
higher rank is better. The `ui`, `general` and `backend` columns are focus weights added to `rank` when
the request names that focus. A `1` means "notably stronger for this kind of work", `0` means "no
advantage". Any model absent from the ranking ranks `-1` and is never selected; it is reported instead.
`refresh` re-checks ids against the live catalog and reports unranked models.

## Eligible models and presets

Preset selection (`mycopilot-fe-mid`, `mycopilot-fe-top`, `mycopilot-ms-mid`, `mycopilot-ms-top` only
— no base) uses only models that are: selectable, ranked, non-deprecated, non-`auto`, have a known
finite blend price, support tools, have a context window ≥ 128000, and are not training on request
data. Within that set:

- **fast:** cheapest eligible model.
- **medium:** best focus-weighted rank within 2x fast's price, else fast.
- **mid heavy:** best rank strictly better than medium within 5x fast's price, else medium.
- **top heavy:** best overall eligible model.
- `costRatio` 1/2/2, `steps` 30/60/120.
- Metadata is copied from the matching `myopencode` template when present; a `variant` is never
  invented.

Full fallback chains (plugin 2.17 fallback is advisory prompt guidance only, provider-keyed and
non-recursive):

```
mycopilot-fe-top -> myopencode-fe-top -> myopencode-fe-base -> myopencode-quota-fallback
mycopilot-fe-mid -> myopencode-fe-mid -> myopencode-fe-base -> myopencode-quota-fallback
mycopilot-ms-top -> myopencode-ms-top -> myopencode-ms-base -> myopencode-quota-fallback
mycopilot-ms-mid -> myopencode-ms-mid -> myopencode-ms-base -> myopencode-quota-fallback
```

`github-copilot` candidates come from `https://models.dev/api.json` `github-copilot.models` joined
with the local `opencode models` probe; `auto`, unavailable, unranked, deprecated/retired,
unknown-cost and tool-less models are excluded, a probe failure fails closed, and cached availability
is used only with `--offline`. Its cost is a blended token-price proxy with no published monthly
quota (`allowance` and `burn` are `null`/unavailable); Copilot moved to usage-based billing on
2026-06-01 and legacy premium-request multipliers are not modeled.

| id                          | rank | ui  | general | backend | notes                                                                                                           | updated    |
| --------------------------- | ---- | --- | ------- | ------- | --------------------------------------------------------------------------------------------------------------- | ---------- |
| deepseek-v4.1-flash         | 79   | 1   | 1       | 1       | blended: lmarena 81, livebench-benchlm 76                                                                       | 2026-12-16 |
| gemini-4-argon              | 79   | 1   | 1       | 1       | blended: lmarena 75, livebench-benchlm 83                                                                       | 2026-12-16 |
| minimax-m4                  | 78   | 1   | 1       | 0       | blended: lmarena 82, livebench-benchlm 73                                                                       | 2026-12-16 |
| qwen4-max                   | 77   | 1   | 1       | 0       | blended: lmarena 83, livebench-benchlm 71                                                                       | 2026-12-16 |
| step-5                      | 72   | 0   | 1       | 1       | livebench-benchlm 72; ui carried from bundled                                                                   | 2026-12-16 |
| glm-5.4                     | 68   | 1   | 0       | 0       | blended: lmarena 76, livebench-benchlm 60                                                                       | 2026-12-16 |
| big-pickle                  | 65   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| hy4                         | 65   | 0   | 0       | 1       | blended: lmarena 68, livebench-benchlm 62; backend carried from bundled                                         | 2026-12-16 |
| kimi-k3.1-pro               | 65   | 0   | 0       | 0       | blended: lmarena 74, livebench-benchlm 56                                                                       | 2026-12-16 |
| muse-ember-1.1              | 65   | 0   | 0       | 0       | blended: lmarena 65, livebench-benchlm 64                                                                       | 2026-12-16 |
| longcat-2.5                 | 64   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| grok-4.7                    | 62   | 0   | 0       | 0       | blended: lmarena 62, livebench-benchlm 61                                                                       | 2026-12-16 |
| claude-haiku-5-5            | 61   | 0   | 0       | 0       | blended: lmarena 51, livebench-benchlm 69, swebench-multilingual 63                                             | 2026-12-16 |
| kimi-k3                     | 58   | 0   | 0       | 0       | blended: lmarena 69, livebench-benchlm 46                                                                       | 2026-12-16 |
| qwen3.8-max                 | 58   | 0   | 0       | 0       | blended: lmarena 71, livebench-benchlm 45                                                                       | 2026-12-16 |
| mimo-v2.6-flash             | 57   | 0   | 0       | 0       | blended: lmarena 61, livebench-benchlm 53                                                                       | 2026-12-16 |
| mimo-v2.6-pro               | 54   | 0   | 0       | 0       | blended: lmarena 59, livebench-benchlm 49                                                                       | 2026-12-16 |
| qwen3.8-flash               | 54   | 0   | 0       | 0       | swebench-multilingual 54; ui carried from bundled                                                               | 2026-12-16 |
| glm-5.3                     | 50   | 0   | 0       | 0       | blended: lmarena 57, livebench-benchlm 43                                                                       | 2026-12-16 |
| deepseek-v4.1-flash-free    | 48   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| gpt-6-luna                  | 46   | 0   | 0       | 0       | blended: lmarena 44, livebench-benchlm 47                                                                       | 2026-12-16 |
| glm-5.3-flash               | 43   | 0   | 0       | 0       | blended: lmarena 52, livebench-benchlm 33                                                                       | 2026-12-16 |
| hy4-flash                   | 42   | 0   | 0       | 1       | lmarena 42; backend carried from bundled                                                                        | 2026-12-16 |
| minimax-m3.1-flash          | 41   | 0   | 0       | 0       | blended: lmarena 45, livebench-benchlm 37                                                                       | 2026-12-16 |
| hy4-flash-free              | 40   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| iceman-contributor-free     | 40   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| iceman-free                 | 40   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| deepseek-v4-pro             | 36   | 0   | 0       | 0       | blended: lmarena 47, livebench-benchlm 24                                                                       | 2026-12-16 |
| flint-v1.1-free             | 35   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| gpt-5.6-luna                | 33   | 0   | 0       | 0       | blended: lmarena 27, livebench-benchlm 38                                                                       | 2026-12-16 |
| mimo-v2.6-flash-free        | 30   | 0   | 1       | 1       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| muse-ember-1.1-free         | 30   | 1   | 1       | 0       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| nemotron-3.5-lightning-free | 30   | 0   | 1       | 0       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| nemotron-3.5-super-vl-free  | 28   | 1   | 1       | 0       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| subq-savant-1.4-free        | 25   | 0   | 1       | 0       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| beam-contributor            | 20   | 0   | 0       | 0       | carried from bundled table; ui carried from bundled; general carried from bundled; backend carried from bundled | 2026-12-16 |
| minimax-m3                  | 19   | 0   | 0       | 0       | blended: lmarena 21, livebench-benchlm 16                                                                       | 2026-12-16 |
| qwen3.7-plus                | 18   | 0   | 0       | 0       | blended: livebench-benchlm 18, swebench-multilingual 18; ui carried from bundled                                | 2026-12-16 |
