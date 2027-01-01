# Catalog API reference

Prices and availability come from live provider-scoped catalogs, never from a hard-coded list and
never from a model's name.

- `opencode-go` and `opencode` keep the existing OpenCode catalog sources (two public endpoints, no
  key required):

| URL                                          | Provider label used in config |
| -------------------------------------------- | ----------------------------- |
| `https://opencode.ai/inference/go/v1/models` | `opencode-go`                 |
| `https://opencode.ai/inference/v1/models`    | `opencode`                    |

Both return OpenAI's list shape: `{ "object": "list", "data": [ ... ] }`.

- `github-copilot` fetches the public `https://models.dev/api.json` `github-copilot.models` section
  and joins its selectable models against the local `opencode models` probe (`github-copilot/<id>`).
  `auto`, unavailable, unranked, deprecated/retired, unknown-cost and tool-less models are excluded.
  A probe failure fails closed (no candidates rather than partial or stale ones); cached availability
  is used only with `--offline`.

Provider catalogs are stored per provider as `catalog-<provider>-<stamp>.json`. The ranking snapshot
(v2) is shared once-daily across providers by model ID and carries no provider-specific catalog
facts.

## Fields consumed

| Field                              | Use                                                                                                                      |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------ |
| `type`                             | Only `"chat"` models are candidates. Image, video, embedding and decision models are skipped.                            |
| `id`                               | The model id. A config reference is exactly `<provider>/<id>`.                                                           |
| `limit.context`                    | A candidate must have at least the baseline model's context window.                                                      |
| `capabilities.tools.supported`     | A candidate without tool support is skipped.                                                                             |
| `capabilities.reasoning.supported` | Recorded; used only to describe a model, never to invent a `variant`.                                                    |
| `modalities.input`                 | `image/png` earns a UI-focus bonus, because reading a screenshot matters for UI review.                                  |
| `cost.text.input.price`            | USD per 1M input tokens. `0` means free.                                                                                 |
| `cost.text.output.price`           | USD per 1M output tokens.                                                                                                |
| `go.monthly_usage.go`              | The Go plan's monthly dollar allowance for that model, shown as burn, never used to gate.                                |
| `go.training`                      | `true` when the provider trains on request data. Such a model is never selected; only published `true` blocks selection. |
| `go.zdr`                           | Whether the provider keeps no request data. Recorded; not used to gate.                                                  |
| `go.limited_regions`               | Region restrictions. Recorded; not used to gate.                                                                         |
| `release_date`                     | Final tie-break between equally ranked, equally priced models.                                                           |

## Blended price

```
blend(model) = 0.25 * input.price + 0.75 * output.price
```

Output is weighted at 75% because coding-agent traffic is output heavy. The result is rounded to six
decimal places, because `0.25 * 0.3 + 0.75 * 1.2` otherwise yields `0.9749999999999999` and every
ceiling comparison becomes a coin toss.

Listed prices in the marketing pages and the prices in this API differ: the API is authoritative, and
all comparisons use API values so ratios stay honest.

For `github-copilot` the same blend is a **blended token-price proxy**. Copilot publishes no monthly
quota or Go limit, so allowance and burn are `null`/unavailable and the `Copilot cost` column reports
the proxy with no Go limit or burn. GitHub Copilot moved to usage-based billing on 2026-06-01; legacy
premium-request multipliers are not modeled. `opencode-go` retains Go quota, burn and 5h/week/month
figures; `opencode` shows a plain `Cost` column.

## Allowance burn

```
burn% per 1M = blend / go.monthly_usage.go * 100
```

On a Go subscription (`opencode-go`), price is a proxy for how fast the monthly allowance is consumed,
not for money leaving the account. The skill shows both; Copilot reports burn as unavailable.

## Provider-scoped `capabilities` columns

| Provider         | Columns                                                                          |
| ---------------- | -------------------------------------------------------------------------------- |
| `opencode-go`    | `Rank \| Model ID \| Capabilities \| Context \| Go limit`                        |
| `github-copilot` | `Rank \| Model ID \| Capabilities \| Context \| Copilot cost` (no Go limit/burn) |
| `opencode`       | `Rank \| Model ID \| Capabilities \| Context \| Cost`                            |

## Known limitations

- **Privacy flags only exist on the Go provider.** `opencode` items carry no `go` node, so their
  training status is unpublished and they are not blocked on that basis. Only a model explicitly
  marked `go.training: true` is never selected. A free tier copied verbatim from an existing preset
  is unaffected.
- `cost.multipliers` raises the price during named windows (for example a 2x factor on weekday
  hours for `deepseek-v4.1-flash`). Selection ignores multipliers; the plan's price is the base price.
- `go.monthly_usage` is an object keyed by plan (`go`, `go-plus`, `go-teams`); the skill reads `go`.
- Listing endpoint availability is not guaranteed: if `models.dev` data is unavailable upstream, items
  still appear with only OpenAI's fields and no `cost`. The skill then treats prices as `0`, which is
  why an empty or costless catalog must be treated as a failed fetch rather than as "everything is
  free".
- `GET https://opencode.ai/inference/go/v1/usage` reports `rolling`/`weekly`/`monthly` percent used. It
  needs a key, is display-only, and the skill never calls it.
