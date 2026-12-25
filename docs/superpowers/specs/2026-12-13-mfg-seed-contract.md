# MFG Seed Data — Contract and Draft Set

**Date:** 2026-12-13
**Revised:** 2026-12-25
**Status:** Draft
**Companion to:** `2026-12-12-mfg-design.md` (D7, D14, D15, D21, D22)
**Purpose:** Fix the shape of the data the importer consumes, and hold the builder-drafted demo set that calibrates it.

## Why a contract at all

`(source_tier, offer_key)` is the dedupe key (D2-1), so the file format is not cosmetic: it decides what a re-ingestion run can update in place and what it creates as a duplicate. Every column below maps to a field on a v1 entity, and nothing here exists that the app does not consume.

## Files

| File                        | Rows (target)                                                               | Entity                                    |
| --------------------------- | --------------------------------------------------------------------------- | ----------------------------------------- |
| `cities.csv`                | 23                                                                          | `CityRegistry` (not an entity)            |
| `card-products.csv`         | 20–25                                                                       | `CardProduct`                             |
| `membership-programmes.csv` | 3–5                                                                         | `MembershipProgramme`                     |
| `sale-seasons.csv`          | 7 (10 columns)                                                                         | `SaleSeason`                              |
| `branches.csv`              | verified branches per merchant per city (curation target 2–5, not enforced) | `Merchant`, `Branch`                      |
| `offers.csv`                | 250–400 (CORE: minimum per-city floor, no upper cap)                        | `Offer`, `OfferWindow`, `EligibilityRule` |

`branches.csv` is the load-bearing file. An offer names a merchant, not a street address, so "20% off at Panda" only becomes visible when a Panda branch falls inside the user's radius. Without branch rows the offer exists and can never be shown. See design decision D16.

Every city in the 23-city registry (`cities.csv`) is eligible for the nationwide offer-data foundation. **Riyadh** remains the default UI city and **Khobar** the owner's hands-on test city; curation targets all registry cities, and a city that cannot meet its floor from real sources is recorded as a documented gap exception (see "Known gap exceptions"). The 250–400 production catalogue, live feeds and density expansion remain later work.

### `cities.csv` columns

The 23-city list is fixed for this slice: cities are not added, removed or renamed during curation, and a city that misses its offer floor stays in the registry as a documented gap exception rather than being dropped. `name_en` is the exact `city` value used in seed CSVs.

| Column      | Type    | Notes                                                          |
| ----------- | ------- | -------------------------------------------------------------- |
| `city_key`  | string  | Stable uppercase key, unique. Frontend/TS and Java lookup key. |
| `name_en`   | string  | English label; also the exact `city` value used in seed CSVs.  |
| `name_ar`   | string  | Arabic label, used for `ar-ly` UI copy.                        |
| `latitude`  | decimal | City centre latitude (WGS84, 5+ decimal places).               |
| `longitude` | decimal | City centre longitude (WGS84, 5+ decimal places).              |
| `region`    | string  | Saudi region name (metadata; not rendered as a UI string yet). |

### `branches.csv` columns

| Column                     | Type    | Notes                                                                           |
| -------------------------- | ------- | ------------------------------------------------------------------------------- |
| `merchant_slug`            | string  | Joins to `offers.csv`.                                                          |
| `merchant_name_en` / `_ar` | string  | Required once per merchant.                                                     |
| `category`                 | enum    | `DINING` \| `ENTERTAINMENT` \| `SHOPPING` \| `GROCERY`; the offer may override. |
| `branch_key`               | string  | `<merchant_slug>-<city>-<short-slug>`, stable.                                  |
| `city`                     | string  | Required; must equal a `cities.csv` `name_en` exactly after trimming.           |
| `address_en` / `_ar`       | string  | The branch address as published.                                                |
| `latitude` / `longitude`   | decimal | **Required.** The entire point of the file.                                     |
| `phone`                    | string  | Where published.                                                                |
| `place_id`                 | string  | Provider id once geocoded, so it is never looked up twice.                      |
| `hours`                    | string  | Where published.                                                                |
| `source_url`               | URL     | Where the branch list came from.                                                |

A single `offers.csv` row flattens five entities. The importer upserts `Merchant` by `merchant_slug`, `Branch` from `branches.csv`, and the offer itself by `(source_tier, offer_key)`.

## Rules that are not negotiable

1. **`source_url` is required and must be the page where the offer is published.** Not a search result, not a competitor's aggregate, not the merchant's home page. This is hard for `dataset_tier=CORE`: a CORE row's `source_url` must be the specific publishing offer page, not a directory, aggregate or home page. Historical `BACKGROUND` rows from 2026-12-13 that point at directory pages remain calibration data and are not demo content.
2. **`last_verified_at` is the date a human or agent transcribed the row**, not the offer's start date. It is what the UI prints as _verified N days ago_.
3. **No invented offers.** If a row cannot be traced to a live page, it is omitted. A demo with 60 true rows is worth more than 400 plausible ones, and a fabricated row is the one thing that would make the savings ledger a lie.
4. **Prices are as advertised.** No VAT adjustment, no currency conversion. `original_price_sar` is used only where the source publishes one.
5. **Dates are ISO 8601 (`YYYY-MM-DD`); times are `HH:MM` in `Asia/Riyadh`.** Empty means unbounded, not "unknown".
6. **`offer_key` is stable.** It is `<source_tier>-<merchant_slug>-<short-slug>`, e.g. `seed-shake-shack-riyadh-15pct`. It must not change when the price changes.

**Single enforcement boundary:** the importer enforces every rule written in this contract, and only rules written here. Prose elsewhere (design notes, findings, incidental remarks) is not an import rule.

## `offers.csv` columns

| Column                                        | Type       | Notes                                                                                                                                                                                                                                                                                                                                                      |
| --------------------------------------------- | ---------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `offer_key`                                   | string     | Stable within `source_tier`. Required, unique.                                                                                                                                                                                                                                                                                                             |
| `source_tier`                                 | enum       | `SEED` \| `AFFILIATE` \| `PARTNER` \| `CARD_NETWORK`                                                                                                                                                                                                                                                                                                       |
| `dataset_tier`                                | enum       | `CORE` \| `BACKGROUND`. Empty means `BACKGROUND`. `CORE` is the strict demo core; everything else is calibration/background.                                                                                                                                                                                                                               |
| `source_url`                                  | URL        | Required. The publishing page. For `CORE` it must be the specific offer page — never a directory, aggregate or home page.                                                                                                                                                                                                                                  |
| `last_verified_at`                            | date       | Required. Transcription date.                                                                                                                                                                                                                                                                                                                              |
| `merchant_slug`                               | string     | Lowercase, hyphenated. Joins rows for the same brand.                                                                                                                                                                                                                                                                                                      |
| `merchant_name_en` / `_ar`                    | string     | Arabic is optional per row and is never invented (D2-6). A row with empty Arabic imports with a `MISSING_ARABIC` warning and stores null; only the UI chrome is guaranteed bilingual until offer copy is curated.                                                                                                                                          |
| `category`                                    | enum       | `DINING` \| `ENTERTAINMENT` \| `SHOPPING` \| `GROCERY`                                                                                                                                                                                                                                                                                                     |
| `channel`                                     | enum       | `IN_STORE` \| `ONLINE` \| `BOTH`. Derived from the page wording; when the page names neither, the row is `BOTH` and the curator must confirm.                                                                                                                                                                                                              |
| `title_en` / `_ar`                            | string     | The offer as the merchant states it ("25% off à la carte").                                                                                                                                                                                                                                                                                                |
| `summary_en` / `_ar`                          | string     | One sentence of terms.                                                                                                                                                                                                                                                                                                                                     |
| `condition`                                   | enum       | `NEW` \| `REFURBISHED` \| `USED` \| `SERVICE`                                                                                                                                                                                                                                                                                                              |
| `price_sar`                                   | decimal    | For fixed-price offers where the source publishes one. Percentage discounts live in title/summary, not here. Empty when not a fixed-price offer.                                                                                                                                                                                                           |
| `original_price_sar`                          | decimal    | Only when the source publishes a was-price for a fixed-price offer.                                                                                                                                                                                                                                                                                        |
| `flyer_url`                                   | URL        | The published catalogue URL, for flyer-style offers.                                                                                                                                                                                                                                                                                                       |
| `flyer_pages`                                 | integer    | The flyer's page count, where published.                                                                                                                                                                                                                                                                                                                   |
| `city`                                        | string     | For a branch-specific offer. Empty means the offer applies at **every branch of the merchant** (coordinates must then be empty) and geography comes from `branches.csv`. Any non-empty `city` must equal a registry `name_en`; empty stays valid only for merchant-wide coordinate-less offers. A branch-specific row with coordinates must name its city. |
| `address_en` / `_ar`                          | string     | The branch address, only for a branch-specific offer.                                                                                                                                                                                                                                                                                                      |
| `latitude` / `longitude`                      | decimal    | Only for a branch-specific offer. Merchant-wide offers take coordinates from `branches.csv`. A row with coordinates must have a non-empty `city`.                                                                                                                                                                                                          |
| `phone`, `website`, `app_url`, `deep_link`    | string     | Any that the source publishes.                                                                                                                                                                                                                                                                                                                             |
| `eligibility_kind`                            | enum       | `NONE` \| `CARD` \| `PROGRAMME`                                                                                                                                                                                                                                                                                                                            |
| `card_keys`                                   | pipe list  | References `card-products.csv` by product key. Product-specific linkage: name exact card products only when the source identifies them. Optional; see scoped eligibility below and the validation rule.                                                                                                                                                    |
| `card_issuers`, `card_networks`, `card_types` | pipe lists | Scoped card eligibility (design D22). Constraints AND across non-empty fields and OR within each pipe list; a user matches through their UserCard → CardProduct `issuer` / `network` / `type`. E.g. `card_issuers=Saudi National Bank`, `card_networks=Mastercard`, `card_types=credit`.                                                                   |
| `programme_key`                               | string     | References `membership-programmes.csv`. Required when `eligibility_kind=PROGRAMME`.                                                                                                                                                                                                                                                                        |
| `eligibility_text_en` / `_ar`                 | string     | How the user reads the rule ("any SNB credit card, Sun–Wed").                                                                                                                                                                                                                                                                                              |
| `valid_from` / `valid_to`                     | date       | Empty = open-ended.                                                                                                                                                                                                                                                                                                                                        |
| `days_of_week`                                | pipe list  | `MON\|TUE\|WED`. Empty = every day.                                                                                                                                                                                                                                                                                                                        |
| `start_time` / `end_time`                     | time       | Empty = all day.                                                                                                                                                                                                                                                                                                                                           |
| `timezone`                                    | string     | `Asia/Riyadh`                                                                                                                                                                                                                                                                                                                                              |
| `confidence`                                  | enum       | `HIGH` \| `MEDIUM` \| `LOW` — how sure the transcription is                                                                                                                                                                                                                                                                                                |
| `notes`                                       | string     | Anything the next curator must know.                                                                                                                                                                                                                                                                                                                       |

`flyer_url` (the published catalogue) and `flyer_pages` (its page count) cover catalogue-style offers, and are absent from the existing 56-row CSV. A row carries a stated discount, a price, a flyer, or a combination — never an empty offer. Groceries are a category, not a different file (design D21).

**Card eligibility has three paths (D22):** (1) exact product link — `card_keys` names one or more known products; (2) scoped eligibility — `card_issuers` / `card_networks` / `card_types` constrain matching cards via UserCard → CardProduct; (3) no-scope fallback (D2-5) — `eligibility_kind=CARD` with none of the above is kept text-only and matches no card filter. `card_keys` is product-specific linkage, not required whenever `eligibility_kind=CARD`.

## Validation the importer must enforce

- Reject a row with no `source_url` or no `last_verified_at` (design rule D7).
- **Card keys and card scope (one normative rule):** a `card_key` naming an unknown product is rejected. A `card_key` naming a known product links that exact product. Otherwise, `eligibility_kind=CARD` with empty `card_keys` imports with a `CARD_WITHOUT_CARD_KEYS` warning when scoped eligibility (`card_issuers` / `card_networks` / `card_types`) is present or under the D2-5 fallback. A CARD row with neither product link nor scope is valid text-only data, but it does not match the "only offers my cards unlock" filter.
- Reject a row that carries `latitude` / `longitude` with an empty `city` — `MISSING_CITY`. This is the rule that rejects `entertainer-ksa-princes-coffee-1` in the 2026-12-13 draft.
- Reject any non-empty `city` on `branches.csv` or `offers.csv` that is not a registry `name_en` (compared after trimming) — `UNKNOWN_CITY: city '<value>' is not in cities.csv` (value trimmed). `MISSING_CITY` still rejects coordinate-bearing rows with a blank `city`; a blank `city` remains valid only for merchant-wide (coordinate-less) offers.
- **`dataset_tier=CORE` is strict:** reject a CORE row whose `source_url` is a directory/aggregate/home page; reject a CORE row with no stated discount, price or flyer; reject a CORE coordinate row without a city (same `MISSING_CITY` rule); reject unknown card or programme references on a CORE row. `BACKGROUND` rows (or empty `dataset_tier`) import with these violations surfaced as warnings and are marked non-demo.
- Reject `days_of_week` containing anything outside `MON…SUN`.
- Reject a duplicate `(source_tier, offer_key)`; a second row with the same key is an update, and a row that disappears between runs is `WITHDRAWN`, never deleted.
- Warn, not fail, on a missing Arabic string: the importer records `MISSING_ARABIC` and stores null (D2-6). No translation is ever invented. A CORE row should carry Arabic title/summary where the source publishes Arabic; where the source is English-only, the CORE row keeps the `MISSING_ARABIC` warning and deliberately exercises the D17 "English only" badge path. The 2026-12-13 draft set has no Arabic offer copy at all.

## Source map for the remaining rows

The demo tranche below is drafted from public sources. The rest of the 250–400 target should come from, in this order:

| Source                                                                           | Yield                                           | Effort                                  |
| -------------------------------------------------------------------------------- | ----------------------------------------------- | --------------------------------------- |
| Bank card-offer pages (Al Rajhi, SNB, Riyad, SAB, SAIB, Albilad, D360, stc bank) | high — one page can carry 20–40 merchant offers | transcribe + normalise card eligibility |
| The Entertainer KSA coverage page                                                | medium — membership-gated, buy-one-get-one      | membership programme + merchants        |
| Brand and mall promotion pages (Riyadh/Khobar malls and other registry cities)   | medium                                          | per-brand lookup                        |
| Affiliate feeds (ArabClicks, Admitad)                                            | high once an account exists                     | adapter work, not curation              |
| Ticketing platforms (events)                                                     | medium                                          | partner conversation                    |

### Supermarket offers are a different instrument

Investigated 2026-12-13, prompted by the "20% off at Panda" example. The card-offer sources in this set carry no supermarket discounts, and that is not a gap in coverage: a Saudi supermarket runs a **weekly flyer price catalogue**, not a card-linked percentage discount.

D4D (Voix.me; 10M+ downloads, 400+ paying retail clients) aggregates exactly those flyers — Hyper Panda, Carrefour, Lulu, Othaim, Tamimi, Nesto, Prime — and its own data model is _merchant + flyer title + page count + days remaining_, because **the flyers are images**. Even the market leader cannot express "20% off"; it expresses "Panda has a catalogue until Thursday".

Consequence, decided 2026-12-13 (design D21): **no second shape.** Groceries are a category; a flyer is an offer whose `flyer_url` is populated instead of a price. So this contract gains three columns rather than a parallel file — `category` accepts `GROCERY`, and `flyer_url` / `flyer_pages` carry the catalogue artefact (both are columns in the `offers.csv` table above). The retailer's own site is the clean source where it exists; D4D-class platforms are evidence that the information is public and per-city, not a licence to copy their content.

### `sale-seasons.csv` columns and rules (active from Plan 4)

`sale-seasons.csv` is active from Plan 4 and its 7 rows are fully sourced. Header, in order: `season_key,name_en,name_ar,start_date,end_date,region,confidence,source_url,last_verified_at,notes` (10 columns).

| Column          | Type   | Notes                                                                                                                                                                                     |
| --------------- | ------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `season_key`    | string | Stable, unique key and the upsert key for the `SaleSeason` seed: re-running the importer updates the row in place.                                                                       |
| `name_en`       | string | English season name; required.                                                                                                                                                            |
| `name_ar`       | string | Arabic season name. A missing Arabic name warns (`MISSING_ARABIC`) and stores null; a translation is never invented.                                                                      |
| `start_date`    | date   | ISO 8601 (`YYYY-MM-DD`).                                                                                                                                                                  |
| `end_date`      | date   | ISO 8601 (`YYYY-MM-DD`); must be on or after `start_date`.                                                                                                                                |
| `region`        | string | Region code; `KSA` for the current rows.                                                                                                                                                  |
| `confidence`    | enum   | `HIGH` \| `MEDIUM` \| `LOW`; how firm the date is (statutory date vs. expected lunar date vs. editorial campaign pattern).                                                                  |
| `source_url`    | URL    | Required; absolute HTTP(S) URL of the public page confirming the date or campaign pattern. A season without `source_url` is rejected.                                                      |
| `last_verified_at` | date | Required; ISO date the row was transcribed or last verified against its source.                                                                                                          |
| `notes`         | string | Curator caveats, including shift risk and campaign-window wording; preserved verbatim.                                                                                                   |

The importer rejects a row with an empty or non-HTTP(S) `source_url` or an empty/malformed ISO `last_verified_at`, rejects `confidence` outside `HIGH`/`MEDIUM`/`LOW`, rejects non-ISO dates or an `end_date` before `start_date`, warns (does not fail) on an empty `name_ar`, and upserts by stable `season_key`. No season may drive a "wait until" answer without a populated `source_url`.

## Demo core and per-city floor (2026-12-22)

CORE serving is nationwide: every registry city is eligible, and the old 12–15 row cap is gone. There is no upper cap on CORE rows — total CORE count is minimum-only, derived from city coverage. A curation target of roughly 75–100 rows gives margin against future withdrawals, but is not enforced. The remaining rows from the 2026-12-13 draft stay historical `BACKGROUND` calibration data: importable for calibration and admin CRUD, but not served on the demo consumer search surface.

### Per-city floor and placement

For each of the 23 registry cities, at least **3 CORE offers** must be servable within 10 km of the city's registry centre, and at least **1** of each city's floor offers must be a physically placeable `IN_STORE`/`BOTH` offer.

- **A CORE `ONLINE` row counts toward every registry city's total floor** because it appears in that city's online section (design D19); one national CORE row can count for several cities.
- **A physical (`IN_STORE` or `BOTH`) CORE row counts for target city X only when** either:
  - it has coordinates, its `city` equals X's `name_en`, and its coordinates are within 10,000 m of X's registry centre; or
  - it is merchant-wide (blank `city`, no coordinates) and its merchant has a `branches.csv` row with registry-valid `city == X`, coordinates present within 10,000 m of X's registry centre, and non-blank `source_url`.
- A physical row must count for X to satisfy X's `>= 1 physical` requirement. Matching-city placement keeps adjacent cities such as Khobar and Dhahran (~4.8 km apart) from cross-counting.
- **Verified branch:** a `branches.csv` row with a registry-valid `city`, coordinates and a non-blank `source_url` counts as verified. The "2–5 branches per merchant per city" target is a non-enforced curation target, not a contract assertion.

Quotas for the CORE set (global, across the full CORE set):

- **≥5** dining/entertainment stated-discount offers with a specific offer-page `source_url`.
- **≥5** offers with actual SAR `price_sar` / `original_price_sar` so the envelope + discount fit inputs are real.
- **≥3** grocery flyer offers with `flyer_url` / `flyer_pages`.
- **≥2** `ONLINE` offers; **≥5** placeable `IN_STORE` offers (CORE `IN_STORE` rows placeable in at least one registry city under the placement rule above).
- Eligibility mix across `NONE` / `PROGRAMME` / `CARD`, with at least some CARD rows scoped or product-linked so the my-cards filter yields both matches and non-matches for a seeded demo user.
- Arabic as above: carry Arabic title/summary where the source publishes it; English-only sources deliberately exercise the D17 badge path; never invent a translation.
- Strict per-row rules are unchanged: every CORE row has a `source_url` pointing at the specific publishing offer page and a `last_verified_at` date; no invented offers; prices as advertised; stable `offer_key`; Arabic copy only where published; unknown card/programme references rejected; coordinate rows must have a registry city.

These quotas and the per-city floor are enforced by a derived contract test that selects CORE rows by `dataset_tier` and derives registry cities and placement from `cities.csv` — not by a hand-maintained `offer_key` list.

### Known gap exceptions (`KNOWN_GAPS`)

A registry city that live-source curation cannot bring to its per-city floor stays in the registry and picker and is recorded as an explicit documented contract exception — never fabricated, never relaxed into a smaller floor, never silently skipped.

- Every registry city below either floor (total `< 3` or physical `< 1`) must appear in the table below with its `city_key`, current verified CORE count (the same servable count the floor uses, including national `ONLINE` rows) and a city-specific source plan.
- An unrecorded gap fails the contract test; a recorded gap whose count no longer matches the computed count, or whose city now meets both floors, fails as stale. Keep the test's `KNOWN_GAPS` map and this table in step; curation removes entries as cities meet the floor, updating contract prose and test together.
- The initial gap list below covered the 21 cities other than `RIYADH` and `KHOBAR` with verified count `9` (online only). Curation on 2026-12-23 added verified Tamimi Markets branches from the official store locator: Jeddah (S502) and Medina (S501), so `JEDDAH` and `MEDINA` now meet the floor through the three merchant-wide Tamimi CORE flyers and were removed from this table; the Eastern batch added Dammam (S117), Dhahran (S126, published address `Dahran, Ajyal`, 9.16 km from Dhahran centre), Al Ahsa (S121) and Jubail (S119), so `DAMMAM`, `DHAHRAN`, `AL_AHSA` and `JUBAIL` also meet the floor and were removed; the Northern/Southern batch added Tabuk (S503, 2.25 km from centre) and Buraydah (S192, 7.99 km from centre), so `TABUK` and `BURAYDAH` also meet the floor and were removed. The remaining gaps keep verified count `9` and a city-specific source plan until curation fills them.

| `city_key`       | Verified CORE count | Source plan                                                                                                                                                                                                                                                    |
| ---------------- | ------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `MECCA`          | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km); brand store locators and OSM Overpass within 10 km of Mecca centre; published Mecca offer pages for branch-specific CORE rows.                                                     |
| `TAIF`           | 9                   | Tamimi Markets official locator checked 2026-12-23 (nearest BAE E236 is 22.7 km away); brand store locators and OSM Overpass for Taif; published Taif offer pages for branch-specific CORE rows.                                                               |
| `QATIF`          | 9                   | Tamimi Markets official locator checked 2026-12-23 (no Qatif store; nearest listed store is in Dammam at 8.5 km and cannot count for Qatif); brand store locators and OSM Overpass for Qatif; published Qatif offer pages for branch-specific CORE rows.       |
| `YANBU`          | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store); brand store locators and OSM Overpass for Yanbu; published Yanbu offer pages for branch-specific CORE rows.                                                                                     |
| `ALULA`          | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store); brand store locators and OSM Overpass for AlUla; published AlUla offer pages for branch-specific CORE rows.                                                                                     |
| `HAIL`           | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Buraydah s192 at 254.8 km); brand store locators and OSM Overpass for Hail; published Hail offer pages for branch-specific CORE rows.                       |
| `ABHA`           | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 96.6 km); brand store locators and OSM Overpass for Abha; published Abha offer pages for branch-specific CORE rows.                          |
| `KHAMIS_MUSHAIT` | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 113.1 km); brand store locators and OSM Overpass for Khamis Mushait; published Khamis Mushait offer pages for branch-specific CORE rows.     |
| `JAZAN`          | 9                   | Tamimi Markets official locator checked 2026-12-23 (Jezan optgroup lists only Aramco E273 at 57.7 km from Jazan centre, so no store within 10 km); brand store locators and OSM Overpass for Jazan; published Jazan offer pages for branch-specific CORE rows. |
| `NAJRAN`         | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is Aramco E273 at 191.5 km); brand store locators and OSM Overpass for Najran; published Najran offer pages for branch-specific CORE rows.                     |
| `AL_BAHAH`       | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E236 at 189.9 km); brand store locators and OSM Overpass for Al Bahah; published Al Bahah offer pages for branch-specific CORE rows.                    |
| `SAKAKA`         | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E239 at 387.0 km); brand store locators and OSM Overpass for Sakaka; published Sakaka offer pages for branch-specific CORE rows.                        |
| `ARAR`           | 9                   | Tamimi Markets official locator checked 2026-12-23 (no store within 10 km; nearest listed store is BAE E239 at 510.9 km); brand store locators and OSM Overpass for Arar; published Arar offer pages for branch-specific CORE rows.                            |

### Freshness

The 7-day `mfg.lifecycle.freshness-ttl-days` gate stays in force: every CORE row needs a current `last_verified_at`, and expiry honestly withholds the row (honest empty/partial states) rather than serving stale offers. Curation must re-verify each retained, promoted or new CORE row against its live `source_url` and re-write `last_verified_at` at verification time before demos and releases; re-shipping an old date is not re-verification.

## Known data issues to fix before CORE

Verified against the current CSVs (2026-12-15):

- **Offers:** `price_sar` / `original_price_sar` are 100% empty; no flyer columns exist yet; all 41 CARD rows have empty `card_keys` (need scope values, `card_issuers` / `card_networks` / `card_types`, or resolvable product keys); many `source_url` values are directory/aggregate pages rather than specific offer pages; `entertainer-ksa-abla-roastery-alsalman` likely points at the wrong source page URL.
- **Branches:** Khobar is covered by the 2026-12-21 Tamimi Markets Khobar branch (31 branches across 12 merchants: 18 Riyadh, 6 Jeddah, 6 Dammam, 1 Khobar); before that the registry had 0 Khobar branches (29 branches across 11 merchants: 17 Riyadh, 6 Jeddah, 6 Dammam, 0 Khobar); Arabic address cells are 0/58, with literal `?` placeholders in 3 rows where the Arabic address was lost; `branch_key` naming inconsistencies (e.g. `bob-s-famous-jeddah-jeddah-7`, `tim-hortons-riyadh-jeddah-22`, `tim-hortons-riyadh-riyadh-15`).
- **Card products:** row `snb-wessam-gold-world` is misaligned — its kredit.ae URL sits in `image_url` and prose sits in `source_url`; 0/12 have `name_ar`; 6/12 have an empty `network`; 11/12 have an empty `image_url`.
- **Membership programmes:** price conflict in one row — `285` in the price column versus "Membership from 650 a year" in notes.
- **Offers with coordinates:** 15 coordinate rows, 14 with a city (13 Riyadh, 1 Jeddah); the empty-city row is `entertainer-ksa-princes-coffee-1`, rejected by `MISSING_CITY`.

## Historical draft set (2026-12-13)

56 rows, 49 merchants, four source domains. Every one of the 29 distinct `source_url` values was re-fetched: HTTP 200, page larger than 100 KB, and the merchant name present in the body. Nothing in the set was invented to fill a gap.

| Dimension   | Result                                                                                                                        |
| ----------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Rows        | 56                                                                                                                            |
| Categories  | 32 DINING · 16 SHOPPING · 8 ENTERTAINMENT                                                                                     |
| Channels    | 35 BOTH · 15 IN_STORE · 6 ONLINE                                                                                              |
| Geography   | 15 coordinate rows (14 with city — 13 Riyadh, 1 Jeddah; 1 empty city) · 42 merchant-wide                                      |
| Eligibility | 41 CARD (all `card_keys` empty) · 15 PROGRAMME                                                                                |
| Confidence  | 55 HIGH · 1 MEDIUM                                                                                                            |
| Arabic      | 0/280 offer cells — see finding 2                                                                                             |
| Sources     | 7 Riyad Bank pages · 1 SAB offers page · 12 STC Bank pages · 9 ENTERTAINER pages (4 domains, 29 distinct `source_url` values) |

Authoritative counts are derived from the registry and CSVs by tests, not from prose in this document.

### Findings that change the build

1. **Card offers name a merchant, not an address.** Every bank offer in the set is merchant-wide: it says "at Shovel" or "at Panda", never which branch. That is not a defect in the data — it is how card offers work — but it means the offer cannot appear in a radius result until the merchant's branches exist. 42 of the 56 rows are in exactly that state; 15 arrive with coordinates because the ENTERTAINER pages publish them (14 with a usable city).
2. **Arabic offer copy is not published in the English sources.** All 56 rows have empty Arabic offer cells (0/280). Either the `/ar/` version of each source is harvested in a second pass, or the UI needs an explicit fallback. A bilingual app showing an empty Arabic offer title is worse than an English fallback with a badge.
3. **The branch registry came from OSM, not from the geocoder.** Tested 2026-12-13: MapTiler geocoding resolved 10 of 49 brand names and most matches were wrong, while one Overpass query per city produced 29 usable branches across 11 merchants (17 Riyadh, 6 Jeddah, 6 Dammam, 0 Khobar). MapTiler stays for map tiles and for turning a known address into coordinates; OSM Overpass is the brand-to-branch tool, with Google Places as the paid fallback.
4. **STC Bank is the highest-yield card source.** Its offers index is server-rendered, lists 49 detail pages, and its detail pages state the title, description, promo code, validity and eligible card tiers in clean text. Twelve offers were kept; the rest were prize draws, cashback campaigns, groceries, car services, or non-Saudi retail, and were excluded because their product domain was either out of scope or unstated. D360 remains unharvested and reproducible from `d360.com/offers`.
5. **Scale.** Reaching 250–400 rows needs roughly six issuer domains plus ENTERTAINER plus geocoding — about one focused session per two sources. The 56-row set is the calibration set the importer needs, not the demo catalogue.

### What is deliberately not in this set

Dammam offers (no source produced a Dammam venue in the pages that loaded), Khobar offers (the 2026-12-13 registry had **0 Khobar branches**, the main blocker for the Khobar demo focus; the demo core later covered Khobar with the Tamimi Markets Khobar branch instead of a Khobar-specific offer row), any Arabic copy, and the D360 offers. All are gaps with known refills, not unknowns. Twenty-five offers were extracted from STC and then dropped on purpose: prize draws, cashback and fee campaigns, groceries, car services and education platforms are outside the v1 categories, and a handful of merchants never state what they sell, so classifying them would have been a guess.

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

The branch registry holds **31 branches across 12 merchants** (18 Riyadh, 6 Jeddah, 6 Dammam, 1 Khobar; the 2026-12-13 snapshot held 29 across 11 merchants with 0 Khobar), built from coordinates published on the source pages plus OSM POIs, with a strict name and category match. That makes **17 of the 56 offers placeable today** — those belonging to merchants present in the branch registry — 6 online-only by nature, and the rest still waiting on branches. Plan 2 measured **55 accepted offers, 12 of 55 within 10 km of central Riyadh** (10 branch-specific + 2 merchant-wide). The 2026-12-15 demo core adds the Tamimi Markets Riyadh S131 and Khobar branches, so the three Tamimi CORE flyers are nearby in both cities. The registry, not the offer count, is what the demo's radius is limited by.

They are a calibration set, not a finished catalogue: enough to exercise the importer, the model and the demo's three categories. The 2026-12-13 tranche covered three cities (Riyadh, Jeddah, Dammam), with **no Khobar branch and no Khobar offer**; the 2026-12-15 demo core shifts the focus to Riyadh and Khobar, with every CORE row traceable to its publishing offer page, and the Khobar branch curated 2026-12-21 makes the merchant-wide Tamimi CORE flyers servable near Khobar centre.
