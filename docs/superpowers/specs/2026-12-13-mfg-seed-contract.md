# MFG Seed Data — Contract and Draft Set

**Date:** 2026-12-13
**Status:** Draft
**Companion to:** `2026-12-12-mfg-design.md` (D7, D14, D15)
**Purpose:** Fix the shape of the data the importer consumes, and hold the builder-drafted demo set that calibrates it.

## Why a contract at all

`(source_tier, offer_key)` is the dedupe key (D2-1), so the file format is not cosmetic: it decides what a re-ingestion run can update in place and what it creates as a duplicate. Every column below maps to a field on a v1 entity, and nothing here exists that the app does not consume.

## Files

| File                        | Rows (target)                      | Entity                                    |
| --------------------------- | ---------------------------------- | ----------------------------------------- |
| `card-products.csv`         | 20–25                              | `CardProduct`                             |
| `membership-programmes.csv` | 3–5                                | `MembershipProgramme`                     |
| `sale-seasons.csv`          | 6–8                                | `SaleSeason`                              |
| `branches.csv`              | 2–5 branches per merchant per city | `Merchant`, `Branch`                      |
| `offers.csv`                | 250–400 (demo: 56+)                | `Offer`, `OfferWindow`, `EligibilityRule` |

`branches.csv` is the load-bearing file. An offer names a merchant, not a street address, so "20% off at Panda" only becomes visible when a Panda branch falls inside the user's radius. Without branch rows the offer exists and can never be shown. See design decision D16.

| Column                     | Type    | Notes                                                                           |
| -------------------------- | ------- | ------------------------------------------------------------------------------- |
| `merchant_slug`            | string  | Joins to `offers.csv`.                                                          |
| `merchant_name_en` / `_ar` | string  | Required once per merchant.                                                     |
| `category`                 | enum    | `DINING` \| `ENTERTAINMENT` \| `SHOPPING` \| `GROCERY`; the offer may override. |
| `branch_key`               | string  | `<merchant_slug>-<city>-<short-slug>`, stable.                                  |
| `city`                     | enum    | `Riyadh` \| `Jeddah` \| `Dammam`. Required.                                     |
| `address_en` / `_ar`       | string  | The branch address as published.                                                |
| `latitude` / `longitude`   | decimal | **Required.** The entire point of the file.                                     |
| `phone`                    | string  | Where published.                                                                |
| `place_id`                 | string  | Provider id once geocoded, so it is never looked up twice.                      |
| `hours`                    | string  | Where published.                                                                |
| `source_url`               | URL     | Where the branch list came from.                                                |

A single `offers.csv` row flattens five entities. The importer upserts `Merchant` by `merchant_slug`, `Branch` from `branches.csv`, and the offer itself by `(source_tier, offer_key)`.

## Rules that are not negotiable

1. **`source_url` is required and must be the page where the offer is published.** Not a search result, not a competitor's aggregate, not the merchant's home page.
2. **`last_verified_at` is the date a human or agent transcribed the row**, not the offer's start date. It is what the UI prints as _verified N days ago_.
3. **No invented offers.** If a row cannot be traced to a live page, it is omitted. A demo with 60 true rows is worth more than 400 plausible ones, and a fabricated row is the one thing that would make the savings ledger a lie.
4. **Prices are as advertised.** No VAT adjustment, no currency conversion. `original_price_sar` is used only where the source publishes one.
5. **Dates are ISO 8601 (`YYYY-MM-DD`); times are `HH:MM` in `Asia/Riyadh`.** Empty means unbounded, not "unknown".
6. **`offer_key` is stable.** It is `<source_tier>-<merchant_slug>-<short-slug>`, e.g. `seed-shake-shack-riyadh-15pct`. It must not change when the price changes.

## `offers.csv` columns

| Column                                     | Type      | Notes                                                                                                                                                                                                             |
| ------------------------------------------ | --------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `offer_key`                                | string    | Stable within `source_tier`. Required, unique.                                                                                                                                                                    |
| `source_tier`                              | enum      | `SEED` \| `AFFILIATE` \| `PARTNER` \| `CARD_NETWORK`                                                                                                                                                              |
| `source_url`                               | URL       | Required. The publishing page.                                                                                                                                                                                    |
| `last_verified_at`                         | date      | Required. Transcription date.                                                                                                                                                                                     |
| `merchant_slug`                            | string    | Lowercase, hyphenated. Joins rows for the same brand.                                                                                                                                                             |
| `merchant_name_en` / `_ar`                 | string    | Arabic is optional per row and is never invented (D2-6). A row with empty Arabic imports with a `MISSING_ARABIC` warning and stores null; only the UI chrome is guaranteed bilingual until offer copy is curated. |
| `category`                                 | enum      | `DINING` \| `ENTERTAINMENT` \| `SHOPPING` \| `GROCERY`                                                                                                                                                            |
| `channel`                                  | enum      | `IN_STORE` \| `ONLINE` \| `BOTH`. Derived from the page wording; when the page names neither, the row is `BOTH` and the curator must confirm.                                                                     |
| `title_en` / `_ar`                         | string    | The offer as the merchant states it ("25% off à la carte").                                                                                                                                                       |
| `summary_en` / `_ar`                       | string    | One sentence of terms.                                                                                                                                                                                            |
| `condition`                                | enum      | `NEW` \| `REFURBISHED` \| `USED` \| `SERVICE`                                                                                                                                                                     |
| `price_sar`                                | decimal   | The price the user pays, where the source publishes one. Empty for percentage offers.                                                                                                                             |
| `original_price_sar`                       | decimal   | Only when the source publishes a was-price.                                                                                                                                                                       |
| `city`                                     | string    | Only for a branch-specific offer. Empty means the offer applies at **every branch of the merchant**, and geography comes from `branches.csv`.                                                                     |
| `address_en` / `_ar`                       | string    | The branch address, only for a branch-specific offer.                                                                                                                                                             |
| `latitude` / `longitude`                   | decimal   | Only for a branch-specific offer. Merchant-wide offers take coordinates from `branches.csv`.                                                                                                                      |
| `phone`, `website`, `app_url`, `deep_link` | string    | Any that the source publishes.                                                                                                                                                                                    |
| `eligibility_kind`                         | enum      | `NONE` \| `CARD` \| `PROGRAMME`                                                                                                                                                                                   |
| `card_keys`                                | pipe list | References `card-products.csv`. Required when `eligibility_kind=CARD`.                                                                                                                                            |
| `programme_key`                            | string    | References `membership-programmes.csv`. Required when `eligibility_kind=PROGRAMME`.                                                                                                                               |
| `eligibility_text_en` / `_ar`              | string    | How the user reads the rule ("any SNB credit card, Sun–Wed").                                                                                                                                                     |
| `valid_from` / `valid_to`                  | date      | Empty = open-ended.                                                                                                                                                                                               |
| `days_of_week`                             | pipe list | `MON\|TUE\|WED`. Empty = every day.                                                                                                                                                                               |
| `start_time` / `end_time`                  | time      | Empty = all day.                                                                                                                                                                                                  |
| `timezone`                                 | string    | `Asia/Riyadh`                                                                                                                                                                                                     |
| `confidence`                               | enum      | `HIGH` \| `MEDIUM` \| `LOW` — how sure the transcription is                                                                                                                                                       |
| `notes`                                    | string    | Anything the next curator must know.                                                                                                                                                                              |

Two columns exist only for catalogue-style offers: `flyer_url` (the published catalogue) and `flyer_pages` (its page count). A row may carry a price, a flyer, or both — never neither. Groceries are a category, not a different file (design D21).

## Validation the importer must enforce

- Reject a row with no `source_url` or no `last_verified_at` (design rule D7).
- Reject `eligibility_kind=CARD` with no `card_keys`, and any `card_key` not in `card-products.csv`.
  Amended 2026-12-14 (D2-5): a CARD row with an empty `card_keys` is accepted with a warning; only a `card_key` that names an unknown product is rejected.
- Reject `days_of_week` containing anything outside `MON…SUN`.
- Reject a duplicate `(source_tier, offer_key)`; a second row with the same key is an update, and a row that disappears between runs is `WITHDRAWN`, never deleted.
- Warn, not fail, on a missing Arabic string: the importer records `MISSING_ARABIC` and stores null (D2-6). The demo set currently has no Arabic offer copy at all, because the source pages publish English only; no row is rejected for it and no translation is invented.

## Source map for the remaining rows

The demo tranche below is drafted from public sources. The rest of the 250–400 target should come from, in this order:

| Source                                                                           | Yield                                           | Effort                                  |
| -------------------------------------------------------------------------------- | ----------------------------------------------- | --------------------------------------- |
| Bank card-offer pages (Al Rajhi, SNB, Riyad, SAB, SAIB, Albilad, D360, stc bank) | high — one page can carry 20–40 merchant offers | transcribe + normalise card eligibility |
| The Entertainer KSA coverage page                                                | medium — membership-gated, buy-one-get-one      | membership programme + merchants        |
| Brand and mall promotion pages (Riyadh/Jeddah/Dammam malls, cinema chains)       | medium                                          | per-brand lookup                        |
| Affiliate feeds (ArabClicks, Admitad)                                            | high once an account exists                     | adapter work, not curation              |
| Ticketing platforms (events)                                                     | medium                                          | partner conversation                    |

### Supermarket offers are a different instrument

Investigated 2026-12-13, prompted by the "20% off at Panda" example. The card-offer sources in this set carry no supermarket discounts, and that is not a gap in coverage: a Saudi supermarket runs a **weekly flyer price catalogue**, not a card-linked percentage discount.

D4D (Voix.me; 10M+ downloads, 400+ paying retail clients) aggregates exactly those flyers — Hyper Panda, Carrefour, Lulu, Othaim, Tamimi, Nesto, Prime — and its own data model is _merchant + flyer title + page count + days remaining_, because **the flyers are images**. Even the market leader cannot express "20% off"; it expresses "Panda has a catalogue until Thursday".

Consequence, decided 2026-12-13 (design D21): **no second shape.** Groceries are a category; a flyer is an offer whose `flyer_url` is populated instead of a price. So this contract gains three columns rather than a parallel file — `category` accepts `GROCERY`, and `flyer_url` / `flyer_pages` carry the catalogue artefact. The retailer's own site is the clean source where it exists; D4D-class platforms are evidence that the information is public and per-city, not a licence to copy their content.

## Draft set: what was actually produced (2026-12-13)

56 rows, 49 merchants, four source domains. Every one of the 29 distinct `source_url` values was re-fetched: HTTP 200, page larger than 100 KB, and the merchant name present in the body. Nothing in the set was invented to fill a gap.

| Dimension   | Result                                                                            |
| ----------- | --------------------------------------------------------------------------------- |
| Rows        | 56                                                                                |
| Categories  | 32 DINING · 16 SHOPPING · 8 ENTERTAINMENT                                         |
| Cities      | 13 with branch coordinates · 42 merchant-wide, awaiting `branches.csv` · 0 Dammam |
| Eligibility | 41 card-gated · 15 membership-gated                                               |
| Arabic      | 0 of 56 — see finding 2                                                           |
| Confidence  | 55 HIGH · 1 MEDIUM                                                                |
| Sources     | 7 Riyad Bank pages · 1 SAB offers page · 12 STC Bank pages · 9 ENTERTAINER pages  |

### Findings that change the build

1. **Card offers name a merchant, not an address.** Every bank offer in the set is merchant-wide: it says "at Shovel" or "at Panda", never which branch. That is not a defect in the data — it is how card offers work — but it means the offer cannot appear in a radius result until the merchant's branches exist. 42 of the 56 rows are in exactly that state; 13 arrive with coordinates because the ENTERTAINER pages publish them.
2. **Arabic offer copy is not published in the English sources.** All 56 rows have an empty `title_ar`. Either the `/ar/` version of each source is harvested in a second pass, or the UI needs an explicit fallback. A bilingual app showing an empty Arabic offer title is worse than an English fallback with a badge.
3. **The branch registry came from OSM, not from the geocoder.** Tested 2026-12-13: MapTiler geocoding resolved 10 of 49 brand names and most matches were wrong, while one Overpass query per city produced 29 usable branches across 11 merchants. MapTiler stays for map tiles and for turning a known address into coordinates; OSM Overpass is the brand-to-branch tool, with Google Places as the paid fallback.
4. **STC Bank is the highest-yield card source.** Its offers index is server-rendered, lists 49 detail pages, and its detail pages state the title, description, promo code, validity and eligible card tiers in clean text. Twelve offers were kept; the rest were prize draws, cashback campaigns, groceries, car services, or non-Saudi retail, and were excluded because their product domain was either out of scope or unstated. D360 remains unharvested and reproducible from `d360.com/offers`.
5. **Scale.** Reaching 250–400 rows needs roughly six issuer domains plus ENTERTAINER plus geocoding — about one focused session per two sources. The 56-row set is the calibration set the importer needs, not the demo catalogue.

### What is deliberately not in this set

Dammam (no source produced a Dammam venue in the pages that loaded), any Arabic copy, and the D360 offers. All three are gaps with known refills, not unknowns. Twenty-five offers were extracted from STC and then dropped on purpose: prize draws, cashback and fee campaigns, groceries, car services and education platforms are outside the three v1 categories, and a handful of merchants never state what they sell, so classifying them would have been a guess.

### How this tranche was produced, so the next one is cheaper

Index pages that returned usable data, with what made them work:

| Index                                                                                         | Why it worked                                                                                                                                |
| --------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `https://www.riyadbank.com/en/personal-banking/credit-cards/offers`                           | server-rendered merchant list; each merchant has its own page with the terms                                                                 |
| `https://www.sab.com/en/personal/compare-credit-cards/credit-card-special-offers/all-offers/` | one page carries 20 offers with applicable cards and validity dates                                                                          |
| `https://www.stcbank.com.sa/en/offers`                                                        | server-rendered, 49 detail links, and each detail page states title, description, promo code, validity and eligible card tiers in clean text |
| `https://theentertainerme.com/en/saudi-arabia`                                                | exposes coordinates in `ld+json`; outlet pages publish offer tiles without login                                                             |

Index pages that did not work on the survey date: `alahli.com` (TLS error), `saib.com` and `albilad.com` (transport errors), `alrajhibank.com.sa` offers pages (client-rendered, "Loading component"), `bankaljazira.com` (client-rendered), `riyadbank.com/en/card-offers1` (navigation hub, not a list), `d360.com/offers` (HTTP 500).

Two mechanical notes the next curator needs. STC detail pages print "Valid until 31 Dec" without a year; the year has to be derived from the offer period, and four offers have a terms date that disagrees with the index. ENTERTAINER pages put the street into `addressLocality`, so a city must come from the address text, a single named city on the page, or the branch coordinates — never from that field.

The drafted rows live beside this file in the same directory:

- `2026-12-13-mfg-seed/card-products.csv`
- `2026-12-13-mfg-seed/membership-programmes.csv`
- `2026-12-13-mfg-seed/sale-seasons.csv`
- `2026-12-13-mfg-seed/branches.csv`
- `2026-12-13-mfg-seed/offers.csv`

The branch registry holds **29 branches across 11 merchants and all three cities** (17 Riyadh, 6 Jeddah, 6 Dammam), built from coordinates published on the source pages plus OSM POIs, with a strict name and category match. That makes **17 of the 56 offers placeable today**, 6 online-only by nature, and 33 still waiting on a branch. The registry, not the offer count, is what the demo's radius is limited by.

They are a calibration set, not a finished catalogue: enough to exercise the importer, the model and the demo's three categories across three cities, with every row traceable.
