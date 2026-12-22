# My Finance Guy (MFG) — Design

**Date:** 2026-12-12
**Amended:** 2026-12-19
**Status:** Draft for approval
**Scope:** A new `mfg` application in the monorepo, its gateway-resident microfrontend, and the first release built on it.
**Author's note:** This document records a product conversation, not just an implementation. The product decisions below were made with the owner in that conversation; the engineering decisions that were mine to make are marked **Call**.

## Intent

MFG is a finance companion for households in Saudi Arabia. You tell it your minimal financial picture — what you earn, what you hold, what you owe — and it tells you the cheapest sane way to spend, save or invest what you have.

The first release proves **one query completely** rather than sketching five:

> "I'm out with my family. What's the best offer I can actually use right now, and should I buy today or wait?"

That query was chosen because it is the only one that needs _all_ of the product: the user's cards (to know what they qualify for), their money (to know what fits), their location (to know what's near), a calendar (to know when to wait), and their history (to know what they'd actually use). If MFG can answer it end to end, the foundation is real.

The day-out query is **one of the finance guy's queries, not the product.** The finance spine — cards, budget envelope, savings ledger — must stay visible in v1 so the product reads as a financial companion rather than a deals app.

**Why this wedge.** Card-offer catalogues already exist and are well built: BetaqaMax (≈2,500 card offers across 36 GCC banks, "add your cards, see what you can use"), Bonokey and Bankkie (credit-card, loan, mortgage and SME-financing comparison). Price-history-in-Saudi also exists: Kanbkam, Beseyat, TechSALE, SaudiPrice. What none of them does is the _moment_: where you are now, what you were about to buy anyway, which of your cards unlocks it, whether waiting is worth it, and a record of what you actually saved. The moat is not the offer list — it is the commitment-and-savings ledger, which gets more valuable the longer the user owns it.

## Goals

### G1 — Moment discovery

- User opens the app and immediately sees offers near them. A **What do you want?** button captures intent when they choose to narrow — `Eat · Fun · Shop`, plus a free-text refine for "steakhouse", "gift", "tyre".
- Results are offers near the user, ordered by a fit score, not by discount percentage alone.
- Each result shows: brand, branch distance, price and original price where published, condition (**new / refurbished / used / service**), whatever unlocks it — a card, a membership, or nothing at all — and the window it is valid.
- Offer detail adds: branch address, opening hours, map, website, phone, app deep link, the eligibility rule spelled out ("needs any SNB credit card, Sunday to Wednesday"), and `verified 2 days ago`.
- Filters: category, distance, price band, condition, "only offers my cards unlock", "open now", "valid tonight".

### G2 — Timing answer

- Every offer answers **now or later**, with a reason and a confidence level.
- Signals, in order of availability: the Saudi sale calendar (White Friday, Founding Day, National Day, Ramadan/Eid, back-to-school, year-end), the offer's own recurrence (weekday-only, happy hour), then — only where it exists — observed price history.
- A low-confidence answer says so ("usually drops in the last week of November; no price history yet").
- Never invent price history. Never present a synthetic series as real.

### G3 — Commitments and the savings ledger

- A user can _commit_: plan tonight (hours), an occasion (days), or watch an item (months). Browsing creates nothing.
- Commitments resolve to **at most one offer each** — which is what prevents double counting.
- Confirmation is asked only of someone who committed, and only when they are already in the app for another reason ("last night — did you end up at Steakhouse?").
- The ledger reports **saved so far**, split into `verified` (affiliate postback or partner redemption), `self-reported` (user confirmed), and never `potential` inside the claimed figure.

### G4 — Budget envelope

- One optional number: what this household can spend on going out this month.
- The plan screen shows planned spend against it ("SAR 410 of 800 · 390 left").
- Framed as a plan, never as a record of their real spending. MFG cannot see their transactions and must not imply it can.

### G5 — Calendar

- A month view combining three things: the sale calendar, recurring offers on their weekdays, dated offers and events, and **the user's own planned occasions**.
- Filtered to the user's cards and city by default.
- This is the surface where "wait until..." lives, and where the deferred watchlist will attach.

### G6 — Bilingual and installable

- Arabic and English from day one, full RTL, no hardcoded strings.
- Installable PWA. Browsing tolerates a bad connection; the last result set and map tiles are cached.

### G7 — Honest by construction

- Every offer row carries `sourceUrl` and `lastVerifiedAt`; nothing reaches a user without both.
- Demo data is marked as demo data in the row, not with a watermark.
- No card number, expiry or CVV, ever.

## Non-goals (v1)

Recorded so they stop being re-litigated:

1. **Watchlist / considered purchases** — price tracking, alerts and best-time-to-buy for phones, laptops, cars. Needs first-party price history; v1 ships the schema and the calendar.
2. **Business self-serve listing portal** — the demo shows a seeded catalogue and a walkthrough of the flow.
3. **Partner redemption verification** — QR or code at the till.
4. **Subscription billing** — metering and entitlements ship; checkout does not.
5. **Open banking / real card detection** — dropped permanently by design, not deferred.
6. **Payments and checkout** — MFG redirects to the merchant; it never transacts.
7. **Investment, card and loan recommendations** — the regulated surface. Even long term it stays "compare and educate".
8. **Basket optimisation** — weekly-basket planning across supermarkets, fuel and pharmacy. Grocery _offers_ are in scope as their own category (D21); what is out is tracking what a household buys week to week and optimising the basket.
9. **Receipt OCR** — rejected: taxes the user to fill our database.
10. **Route/corridor search** — v1 is radius; "on the way home" is v1.5.
11. **Conversational AI answers** — v1 answers are computed from data, not generated. See D9.
12. **Push notifications**, beyond the one confirmation prompt delivered on next open.

## Anti-goals

These make the product a failure even if the code works:

- A savings number computed from clicks. One loose claim poisons the ledger.
- A paywall in front of the core browsing experience.
- A map-first UI that bills a map load every time the app opens.
- Storing payment credentials or asking for bank logins.
- Presenting a large discount as "the best offer" when it requires a card the user doesn't hold.
- Generating an entity from a JDL instead of the entity sub-generator (repo rule).
- Adding a second gateway — the UI is a federation remote.
- Copy hardcoded in components; every string goes through i18n.

## Constraints

- **Repo conventions** (from root `AGENTS.md`): reactive Spring WebFlux, Gradle, OAuth2 via Keycloak, Consul discovery, React client, Vitest for unit tests, Cypress for e2e, generated layers produced by generators rather than by hand.
- **Ports**: 8085 backend, 9005 webapp dev — the next free pair after `payments` (8084/9004). Add to `kill:all`.
- **PostGIS is not in the stock JHipster Postgres container.** The `mfg` datasource needs a `postgis/postgis` image in `src/main/docker/`.
- **A PWA cannot track location in the background.** The browser only reports position while the app is open. "Along my route" therefore means _a route the user named_, not passive tracking.
- **iOS web push requires the PWA to be installed.** Confirmations therefore default to the next app open, not a notification.
- **JHipster 9.4.0 generates no PWA support** — verified: `jhipsterVersion` is `9.4.0` in `gateway/.yo-rc.json`, and `pwa` appears nowhere in `node_modules/generator-jhipster/dist`. There is no `pwa` key in JDL either. PWA is a post-generation `vite-plugin-pwa` addition.
- **PDPL** applies to the financial profile: minimum collection, purpose limitation, deletion on request, and explicit consent for location. See D7 for the deletion procedure.
- **mada** is mandatory for later billing and is not supported by Stripe; **ZATCA** e-invoicing applies to B2C subscriptions; prices include 15% VAT.
- **Offer data has no open API in KSA.** Coverage comes from affiliate feeds, partner agreements, card-network publisher programmes, or curated public sources.

## Approaches considered

### Where it is built

1. **New JHipster app in the monorepo.** Chosen. React is already the repo's client, and the JHipster client brings i18n, RTL and OAuth2 plumbing that would otherwise be hand-built. Coherence with the fleet, CI and deployment come free.
2. **Standalone PWA + separate backend.** Fastest to a demo, but a second auth system, a second CI, and a migration the owner would resent later.
3. **Portfolio app with a purpose-built frontend.** Rejected once the React correction landed: its only advantage was avoiding an Angular client that the repo does not use.

### How offer data is sourced

Ranked best-to-worst; v1 uses a mix with a fixed order rather than one source.

1. **Card-network publisher programmes** — Visa Offers Network, Mastercard's offers content platform. Structured, legal, publisher-facing. Slow to approve, thin KSA coverage today. Apply now, in parallel.
2. **Affiliate publisher feeds** — ArabClicks, Admitad (215 KSA programmes), ArabyAds. Instant, legal, machine-readable, and they pay commission. Product discounts, not card-gated offers.
3. **Merchant and POS partnerships** — direct, or via delivery middleware. The only route that yields branch-level, time-windowed truth for dining.
4. **Deal-marketplace partnerships** — aggregator-to-aggregator.
5. **Commercial data vendors** — structured delivery/price feeds. Acceptable for realistic demo data if labelled.
6. **Crawling and curating** — last resort. Brittle, legally grey, hundreds of hours a year. Never the foundation.

### How timing is computed

- **Calendar-first** (chosen): sale seasons plus each offer's own recurrence. Shippable on day one, honest, no price data needed.
- **Price-history-first** (rejected for v1): the honest version needs months of first-party observation; the licensed version does not exist for `amazon.sa` at all — Keepa covers 11 marketplaces and camelcamelcamel 8, neither includes Saudi Arabia.

### How purchases are confirmed

- **Ask everyone** (rejected): interrogates window shoppers, who never bought anything and cannot answer.
- **Infer from clicks** (rejected): frictionless and dishonest.
- **Receipt OCR** (rejected for v1): an entire product of its own.
- **Commitment-only** (chosen): the question is asked only of someone who declared intent, and only when they reopen the app.

### Map provider

- **Google Maps** (rejected as default): best Arabic place search, `$7` per 1,000 dynamic map loads after 10,000 free, with volume bands. Fine at 1,000 users (~$0–70/month), painful at 10,000 (~$1,190/month).
- **MapLibre + MapTiler** (chosen): `$30/month` for 25,000 sessions, better PWA citizenship because vector tiles cache, no per-load lock-in.
- **Google Places behind a one-file adapter**: used only where Arabic place search quality is visibly worse, and cached hard — one lookup per merchant branch, refreshed quarterly, never per request.

## Decisions

### D1 — Shape in the monorepo

`mfg` is a **microservice with a front-end**, registered as a federation remote in the gateway. Not a gateway. App config (written to `mfg/mfg.jdl` at generation time, then never regenerated): `applicationType microservice`, `reactive true`, `authenticationType oauth2`, `buildTool gradle`, `clientFramework react`, `databaseType sql`, `prodDatabaseType postgresql`, `enableHibernateCache false` (R2DBC, not JPA — the flag is meaningless here), `serviceDiscoveryType consul`, `serverPort 8085`, `testFrameworks [cypress]`, `languages [ar, en]`.

Entities are **not** in that JDL. Per repo rule, each entity is added with the entity sub-generator using the generator's needles.

Gateway wiring is the documented convergence work: `routes.tsx`, `menus/entities.tsx`, `typings.d.ts`, and the federation contract spec.

### D2 — Storage

**PostgreSQL + PostGIS.** No `JSONB` in v1 — that was speculative flexibility, and every attribute the offer model actually needs is now an explicit field. Adding a column later is cheaper than diverging from the generator now.

Reasoning, in order: the ledger needs exact money (`NUMERIC`, not floating point); the graph of offer → eligibility → commitment → savings is relational and the audit question "why does it say SAR 1,240" must be a join; radius and corridor queries want `ST_DWithin`.

**How spatial data survives a generator-owned schema.** The entity sub-generator has no geography field type, so `Branch` is generated with `latitude` and `longitude` as plain decimal fields — no hand-written column inside a generated layer. Distance and radius are resolved in a custom repository using `ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)`, and a Liquibase changeset adds a functional GiST index over that expression. The repo's generator rule stays intact and regenerating an entity cannot destroy the spatial model.

`enableHibernateCache: false` follows from R2DBC, not from a performance judgement.

### D3 — The domain model

Thirteen entities in v1. Names are the generator's; fields are the design.

| Entity                | Purpose                             | Key fields                                                                                                                                                                                                                                                                                                            |
| --------------------- | ----------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `CardProduct`         | A card as a product, not an account | issuer, name, network, type (credit/charge/prepaid/debit, including Mada debit), tier, imageUrl                                                                                                                                                                                                                       |
| `UserCard`            | Which products a household holds    | userKey, cardProduct, label ("mine", "husband's")                                                                                                                                                                                                                                                                     |
| `Merchant`            | The brand                           | nameEn, nameAr, slug, category, logo, website, phone, appUrl                                                                                                                                                                                                                                                          |
| `Branch`              | A physical location                 | merchant, addressEn, addressAr, city, latitude, longitude, placeId, hours, verifiedAt                                                                                                                                                                                                                                 |
| `Offer`               | The commercial claim                | merchant, branch (null = every branch of that merchant), channel (IN_STORE/ONLINE/BOTH), titleEn/Ar, summaryEn/Ar, category (DINING/ENTERTAINMENT/SHOPPING/GROCERY), condition, price, originalPrice, currency, externalId, status, sourceTier, sourceUrl, lastVerifiedAt, confidence, deepLink, flyerUrl, flyerPages |
| `OfferWindow`         | When it is valid                    | offer, validFrom, validTo, daysOfWeek[], startTime, endTime, timezone                                                                                                                                                                                                                                                 |
| `EligibilityRule`     | What unlocks it                     | offer, kind (CARD/PROGRAMME/NONE), cardProduct?, cardIssuer?, cardNetwork?, cardType? (D22), programme?, textEn/Ar                                                                                                                                                                                                    |
| `MembershipProgramme` | Non-card memberships                | name (Entertainer, Qitaf), price, renewalPeriod, affiliateUrl                                                                                                                                                                                                                                                         |
| `Commitment`          | Declared intent                     | userKey, kind (PLAN/OCCASION/WATCH), status, startsAt, deadline, city, budgetAmount                                                                                                                                                                                                                                   |
| `CommitmentItem`      | One resolved line of intent         | commitment, offer, plannedAmount, outcome, resolvedAt                                                                                                                                                                                                                                                                 |
| `SavingsEvent`        | The ledger                          | userKey, commitmentItem, offer, amount, grade (VERIFIED/SELF_REPORTED), evidenceRef, occurredAt                                                                                                                                                                                                                       |
| `BudgetEnvelope`      | The month                           | userKey, category, periodStart, periodEnd, amount                                                                                                                                                                                                                                                                     |
| `SaleSeason`          | Editorial calendar                  | key (white-friday, founding-day, national-day, ramadan), nameEn/Ar, startDate, endDate, region                                                                                                                                                                                                                        |

Supporting, also v1: `PreferenceSignal` (category/merchant/attribute weights, written by chip taps and confirmations), `UsageEvent` (feature, costUnits, occurredAt).

`CardProduct` represents credit, charge, prepaid and debit cards, including Mada debit cards: the type and network fields must be able to represent all of them, and the catalogue needs at least one Mada/debit product per demo issuer where relevant.

Model rules that matter more than the rest:

- **A `CommitmentItem` resolves at most once**, to at most one offer. Every savings figure is a sum over resolved items, so the number is reproducible.
- **`CommitmentItem.outcome ∈ {USED, NOT_USED, LAPSED}`.** A `SavingsEvent` row is creatable only from an item whose outcome is `USED`. Confirmation sets `resolvedAt` via a conditional update and is idempotent: a second confirm returns the first result, and concurrent confirms resolve single-winner. Saved figures sum only `USED` items; `NOT_USED` and `LAPSED` render as history, never as savings.
- **`SavingsEvent.grade` is immutable.** An estimate can be upgraded to verified by an affiliate postback; nothing is ever downgraded silently.

### D4 — Radius

The owner's stated figure was 50 km. **Call:** default to **10 km**, with 50 km as the maximum the user can set. A 50 km radius from a mall in Riyadh is most of the city, which makes "near me" meaningless and the fit score uncomputable. 50 km stays as the ceiling, and as the default for the calendar's city filter.

### D5 — Home opens on offers, not on a question

Supersedes the earlier "chips first" choice (decided 2026-12-13). Opening the app shows every offer near the user immediately, with a prominent **What do you want?** button above the list. Chips are a filter bar on the results, not a gate in front of them.

- The first screen paints from the last known location, then refines when a fresh fix arrives. Something useful must be on screen before the location resolves.
- **Cold open without location.** When there is no last-known location or location permission is denied, paint results around the default city centre (the last chosen city, default Riyadh) labelled "Near Riyadh — set your location", with a manual city/location picker on the same screen. The 60-second demo target is measured on this no-location/denied path.
- **A separate engineering budget.** Cached shell interactive in seconds, warm results fast. The 60-second demo gate is a demo flow target, not the performance target.
- **What do you want?** opens intent capture: chips (`Eat · Fun · Shop`) plus free text. It narrows an existing list; it does not create one.
- A chip tap remains a preference signal, and so does ignoring a chip. Ignored-chip signals decay rather than becoming permanent negative weights from one session.
- Discount input is zero/vacuous when prices are absent. The e2e asserts deterministic ordering on demo fixtures.

Why: the promise is "open it and see what's good around you". A mandatory question before any value delays that promise at the exact moment the user is standing in a car park.

### D6 — Identity, the anonymous surface, and the merge

**Anonymous-first.** Location, chips and offer browsing work with no account. The account is created at the first commitment (a plan, an occasion, a watch) — the first moment there is something worth keeping.

**The anonymous API surface is a deliberate departure from the rest of the fleet**, where every `/api/**` call answers 401 without a bearer token. `mfg` exposes an enumerated allowlist in one place (`SecurityConfiguration`), with a contract test that walks every generated and custom endpoint unauthenticated and asserts 401 everywhere except the allowlist. The public GETs are offer search, offer detail, card catalogue, sale seasons, and the eligibility and window data those render. Nothing under commitments, savings or envelopes is public. Anonymous writes are limited to the rows the merge re-keys (below) and never include `SavingsEvent`.

**An anonymous visitor may create only the rows the merge re-keys**: `Commitment`, `CommitmentItem`, `BudgetEnvelope`, `UserCard`, `PreferenceSignal`, `UsageEvent`, keyed by a server-issued anon key. Nothing else is persisted against an anonymous key: no location, no query history, no envelope amount beyond the `BudgetEnvelope` row.

**What the client sends with each anonymous query**: latitude/longitude and the card product ids it holds only. The envelope amount is never accepted on the anonymous surface and never in query strings. The server scores with the same algorithm it uses for a signed-in user; an anonymous visitor simply has empty preference weights and no history.

**The anon key** is generated server-side (≥128-bit opaque), returned once, and bound to an HttpOnly SameSite cookie. **`userKey`** is a plain column holding the Keycloak `sub` claim for signed-in users, and the server-issued anon key prefixed `anon:` for anonymous ones. It is **not** a relationship to the generator's shared `User` entity: `userKey` scopes rows inside this service, and coupling thirteen entities to a global user table buys nothing and costs a cross-service join.

**The merge on first login** is one idempotent endpoint: `POST /api/identity/merge` reads the anon key from that cookie — never the request body; a body-supplied `anonKey` is ignored. It re-keys `Commitment`, `CommitmentItem` (by cascade), `BudgetEnvelope`, `UserCard`, `PreferenceSignal` and `UsageEvent` from `anon:<key>` to `<sub>`, then tombstones the anonymous key. A tombstoned key returns the current state and re-keys nothing; concurrent merges resolve first-writer-wins via a conditional `UPDATE` on the tombstone. Conflicts follow _server rows win, anonymous rows are attached, nothing is summed_: a user who already has an envelope on the server keeps it, and the anonymous envelope is closed at its `periodEnd`. A second device starts a fresh anonymous session and merges on login the same way.

**Invariant:** `SavingsEvent` rows exist only under a signed-in `sub` (confirmation requires login); merge never touches `SavingsEvent`.

**Rate limiting.** A hard per-IP token bucket with a trusted-proxy setting for client-IP extraction. Per-key anonymous quotas are soft accounting that degrade gracefully (list-only/OSM raster) and never hard-block; CGNAT/shared IPs mean limits degrade, not block. Device-key rotation is a soft-accounting limitation. Anonymous metering uses the server-issued anon key (align D10).

**An abandoned login loses nothing.** Draft state is device-local and keyed to the anonymous id, so returning to the app resumes where the redirect left off. The MFG realm's self-registration setting is part of this branch's Keycloak configuration, not an assumption.

### D7 — Data tiers and the hard rule

`Offer.sourceTier` is one of `SEED | AFFILIATE | PARTNER | CARD_NETWORK`.

**v1 ships a working importer, not four adapters.** One `SourceAdapter` interface (`fetch() → OfferDraft[]`), one implementation that reads a CSV or JSON file, and run triggers: an admin-only endpoint, a Gradle-callable entry point, and — since Plan 3a.5 — the DB-locked hourly lifecycle job. Plan 3a.5 revises the earlier "never a schedule" rule consciously; see `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` and "Plan 3a.5 decisions (2026-12-20)" below. The affiliate, partner and card-network adapters are written against the same interface when their accounts exist. This is deliberately an operable path rather than a Liquibase fixture, because a fixture never exercises the pipeline that production will run.

**Dedupe and withdrawal.** `Offer.offerKey` is the stable key within a source tier, and a unique constraint on `(source_tier, offer_key)` makes re-ingestion an upsert. `externalId` is reserved for future affiliate feeds and is not the key. `sourceUrl` alone is not a key - merchant URLs change, and one page can carry many offers. Nothing is deleted means **no `Offer`, `Merchant` or `Branch` row is hard-deleted**: an offer missing from a new run becomes `status = WITHDRAWN` (with `withdrawn_at` stamped since Plan 3a.5), and a passed `validTo` renders as `EXPIRED` — materialized as `status = EXPIRED` and `expired_at` by reconciliation since Plan 3a.5, while the read-time `EXPIRY_FILTER` stays as the display safety net. Re-import atomically replaces `OfferWindow`/`EligibilityRule` children per-offer upsert (a documented deviation), and no user-owned row may reference those children by id — a contract test enforces it. `SavingsEvent` rows keep pointing at the offer they resolved on, which is why withdrawal cannot mean deletion.

**Withdrawn/expired plan state.** A `WITHDRAWN` or `EXPIRED` offer vanishes from search, but a commitment pointing at it renders an explicit "offer no longer available" state.

**PDPL deletion procedure.** On deletion request: delete `UserCard`, `Commitment`, `CommitmentItem`, `BudgetEnvelope`, `PreferenceSignal`, `UsageEvent` for the user's `sub`, and delete the Keycloak account. Retained `SavingsEvent` rows are re-keyed to an unlinkable random id so no row points at an identifiable person (aggregate integrity preserved); offer the user an export of their ledger first. Anonymous keys and their rows are deleted on merge or by the 30-day inactivity sweep.

**The rule: no offer is servable without `sourceUrl` and `lastVerifiedAt`.** Everything else about sourcing is negotiable. The `sourceUrl` rule applies hard to `dataset_tier=CORE` rows; `BACKGROUND` rows from the 2026-12-13 tranche that point at directory pages are background/non-demo. Since Plan 3a.5, `last_verified_at` freshness is also a read-time TTL for CORE offers: serving queries require it to be within the configured `freshness-ttl-days` (7 days default). CORE rows need periodic re-verification (at minimum before demos and releases) against their live `source_url`, with `last_verified_at` re-written at verification time; expiry produces honest empty states rather than stale offers.

Demo policy: a 23-city nationwide foundation from the curated `cities.csv` registry, with **Riyadh** as the default UI city and **Khobar** as the owner's hands-on test city; the 250–400 production catalogue, live feeds and density expansion remain later work. Offers are drawn from real public sources, attributed, dated, and marked `SEED`. The **demo core** is every offer flagged `dataset_tier=CORE` in `offers.csv`: per-city minimum floors and strict rules (see the seed contract and `2026-12-22-mfg-nationwide-offer-data-design.md`), with no upper row cap; remaining rows are `BACKGROUND` warning-only: importable for calibration and admin CRUD, but not served on the demo consumer search surface. Demo core quotas, placement and documented gap exceptions live in the seed contract. Two demo accounts: a **cold** account proving onboarding, and a **warm** account ("Sara, Riyadh, family of four, six months of history") whose `SavingsEvent` rows were written through the same path a real user would use.

### Plan 2 decisions (2026-12-14)

Plan 2 implements the offer pipeline. Four decisions were approved on 2026-12-14 and supersede or fix earlier text.

- **D2-1 - the upsert key is `(source_tier, offer_key)`.** This supersedes the `(sourceTier, externalId)` key stated above. `Offer.offerKey` is `varchar(255) NOT NULL` while `externalId` is nullable and absent from all 56 seed rows, and the seed contract already fixes `offer_key` as "stable within `source_tier`. Required, unique". `external_id` stays reserved for future affiliate feeds.
- **D2-2 - Plan 2 imports the real 56-row dataset**, not a toy fixture, proving the pipeline end to end.
- **D2-3 - the nearby search ships as authenticated `GET /api/offers/nearby`.** The public read surface, rate limiting and UI belong to Plan 3a. No `SecurityConfiguration` change is needed in Plan 2: `/api/**` already requires authentication.
- **D2-4 - branch coverage is accepted as-is (29 branches)**, measured and documented rather than fixed in this plan. Twelve of the 55 accepted offers resolve within 10 km of central Riyadh (24.7136, 46.6753) - 10 branch-specific plus 2 merchant-wide; the test asserts that number and the comment says it tracks the registry, not the code. These 56-row registry counts (29 branches; 12 of 55 accepted offers within 10 km of central Riyadh) are a historical snapshot of the Plan 2 dataset, not a demo-core requirement — the demo core's strict rules and quotas live in the seed contract.
- **D2-5 (derived from D2-2) - a `CARD` row with an empty `card_keys` is accepted with the `CARD_WITHOUT_CARD_KEYS` warning.** All 41 CARD rows in the real set name the eligible cards as free text and reference no product in `card-products.csv`; rejecting them would leave 14 importable rows. Such a row becomes an `EligibilityRule` with `kind = CARD`, no `cardProduct`, and its `eligibility_text_en/ar`. A `card_key` that names a product absent from `card-products.csv` is still rejected.
- **D2-6 - a row with empty Arabic is accepted with a `MISSING_ARABIC` warning, and the importer never invents a translation.** The fetched pages publish English only, so `offers.csv` populates 0 of 280 Arabic cells and `branches.csv` 0 of 58; "Arabic required for all demo rows" is unachievable for bank-sourced offers. The importer records one warning per affected row, leaves the column null, and Arabic mode renders translated chrome around English merchant copy - a visible, recorded gap. **Gate for Plan 3a:** no consumer screen may claim to be fully bilingual until Arabic offer copy is curated.

### Plan 3a.5 decisions (2026-12-20)

Plan 3a.5 implements the offer lifecycle foundation. The governance revisions are recorded in `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`; "nothing is deleted" stays unchanged. Seven decisions were settled for the slice:

1. **D3.5-1 — Governance ADR:** `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` revises "never a schedule", "freshness is a write-time guarantee only" and "`EXPIRED` is never written" while keeping "nothing is deleted"; design spec and `mfg/AGENTS.md` data-import rules are amended to match.
2. **D3.5-2 — Soft lifecycle truth:** `offer.expired_at`, `offer.withdrawn_at`, `offer.last_seen_at` are naive-UTC timestamps; `offer_status_history` is append-only with `(offer_id, from_status nullable, to_status, reason, occurred_at)`; reactivation clears `expired_at`/`withdrawn_at` and records the transition.
3. **D3.5-3 — Reconciliation:** an `ACTIVE` offer is materialized `EXPIRED` only when it has at least one window and **all** windows have a non-null `valid_to < now UTC`; no-window, open-ended and future-window offers are not expired by reconciliation. Already-`WITHDRAWN` rows with null `withdrawn_at` are stamped.
4. **D3.5-4 — Freshness guard:** every CORE serving query (`findNearby`, `findOnline`, `findServableById`) adds `o.last_verified_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => :freshness_ttl_days)`; existing `EXPIRY_FILTER` stays as the display safety net.
5. **D3.5-5 — Ingestion:** `OfferLifecycleScheduler` runs hourly (`mfg.lifecycle.cron`, default `0 0 * * * *`) when `mfg.lifecycle.enabled=true`; `OfferLifecycleService.runOnce(now)` takes a scheduler advisory lock, ingests `<mfg.lifecycle.drop-directory>/offers.csv` when present, then reconciles, and always releases the lock. Ingestion retries up to `max-attempts` total attempts with `retry-backoff` delay and persists one `import_run` row per invocation plus one `import_rejected_row` per rejection.
6. **D3.5-6 — Import serialization:** `OfferImportService.importOffers` holds a PostgreSQL advisory lock for the whole run; the upsert offer + replace children step is one transaction. Scheduled ingestion holds a separate scheduler lock so reconciliation never overlaps another scheduled invocation.
7. **D3.5-7 — Test profile:** `mfg/src/test/resources/config/application.yml` disables the scheduler (`mfg.lifecycle.enabled: false`) and sets `mfg.lifecycle.freshness-ttl-days: 3650` so fixed-date seed fixtures stay servable; freshness behaviour is proven by a dedicated IT overriding the TTL to 7 with relative timestamps.

### D8 — Timing engine

A signal ladder, each rung carrying a confidence:

| Rung           | Source                                   | Confidence |
| -------------- | ---------------------------------------- | ---------- |
| Sale season    | `SaleSeason` editorial data              | high       |
| Recurrence     | `OfferWindow`                            | high       |
| Observed price | first-party history, when ≥90 days exist | high       |

GASTAT's CPI is deliberately **not** a rung. A national monthly index says nothing about whether to buy a phone this weekend; it was drafted here, the reviewer caught the inconsistency with G2, and it does not survive. It returns only if a specific question it answers appears.

The answer format is fixed: `buy now` / `wait until <date>` / `unknown`, plus a one-line reason and a confidence. `unknown` is a legitimate answer and must be rendered.

No `SaleSeason` drives a "wait until" answer without a populated `sourceUrl`. The sale-seasons contract activates in Plan 4 (current unsourced rows are editorial drafts; D7's `sourceUrl` rule does not apply until then).

### D9 — Answer surface, not a chatbot

**Call:** v1's "Ask" is a structured entry point, not free-form generation. It captures intent and answers from computed data ("this fits your month", "cheaper at 7pm", "you qualify"). A conversational layer needs an LLM, guardrails against hallucinated financial claims, and a compliance story; that is v1.5, and it is the right ambition — just not the foundation.

### D10 — Subscription seam

Meter now, bill later.

- **Free and unmetered**: list browsing, offer detail, the ledger.
- **Metered**: the expensive verbs — `map_session`, `place_search`, `route_search`, `concierge_answer`. Each is a `UsageEvent` with a cost weight.
- `QuotaPolicy` is configuration, not code: per feature, per period, per plan.
- **v1 defaults**, all tunable without a deploy: `map_session` 120/month, `place_search` 60/month, `route_search` 20/month. `concierge_answer` has no v1 quota because the feature does not exist yet. A confirmed redemption earns 5 `map_session` and 2 `route_search` credits, capped at twice the monthly allowance. Anonymous visitors are metered against the server-issued anonymous key with the same defaults.
- `Entitlement` resolves plan + remaining quota + earned credit into "what may this user do now".
- **Confirmed redemptions earn bounded usage credit.** This reuses the ledger's confirmation step as the currency with a bounded incentive: self-reported confirmations earn credits capped at ≤2 counting confirmations/month; gaming buys quota, never credibility. The verified-share metric counts only `VERIFIED` grade (requires postback).
- Exhaustion degrades gracefully to the cheaper surface ("today's route searches are used — here's the list"), never a hard wall.
- No billing code in v1. When it lands: mada-capable gateway (Moyasar / Tap / HyperPay / PayTabs), ZATCA invoice, 15% VAT, web checkout (PWA means no app-store IAP obligation).

### D11 — Maps

MapLibre GL JS with MapTiler tiles; list-first results with the map behind a tap; navigation deep-links to the platform map app; the corridor is a buffered polyline in PostGIS rather than a paid routing call. Google Places sits behind a single adapter module, used only for Arabic place search, with results cached per branch.

The ADR-level consequence: **map loads are a product design decision, not a vendor negotiation.** List-first cuts them by roughly 80%.

### D12 — PWA

`vite-plugin-pwa` after generation. Manifest, icons, an explicit update prompt, and a cache strategy: the service worker caches the app shell, anonymous offer-search responses and tiles only. It never caches commitments, savings, envelope or auth responses, and logout clears the service-worker caches. Not a generated service worker: we want control over what goes stale, because a stale offer is worse than no offer. Verify Keycloak redirect/login inside installed-PWA standalone display mode in Plan 5.

### D13 — Anti-scope: what the app must never say

Three sentences MFG may not produce without the evidence named:

1. "You saved X" — unless X sums resolved commitments with a grade.
2. "It's cheaper in November" — unless a `SaleSeason` or observed history backs it, and then with its confidence.
3. "This fits your month" — as a plan against the envelope, never as a statement about money already spent.

Affiliate disclosure: any offer with `sourceTier=AFFILIATE` or a monetized deep link displays an explicit "affiliate link" marker.

### D14 — Generated entity screens are admin-only

Every entity gets its standard generated list/detail/edit screens, menu entry and i18n — that is what the generator produces, and hand-replacing it would break the repo's generator rule while throwing away the admin surface the demo needs.

**All thirteen are routed under `ROLE_ADMIN` only.** No user-facing surface is a generated entity screen: intent chips, results, offer detail, plan, calendar and ledger are bespoke and read through purpose-built endpoints. This also gives the demo an operable way to edit offers without a redeploy, which is what makes a 250–400 row seed set maintainable at all.

**Enforcement.** Every generated entity REST endpoint requires `ROLE_ADMIN` (not merely authentication). `SecurityConfiguration` pins each generated `/api/<entity>/**` to `hasAuthority(ROLE_ADMIN)`, with the path list derived by test from the generated resource classes; a non-admin authenticated token gets 403. Ship this as the first task of Plan 3a.

### D15 — Which integrations are live in v1

| Integration         | v1 status                                                                                                                                                                                                                                                                                                                                                                                                                       |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| MapLibre + MapTiler | Live. Falls back to a plain OSM raster style when no key is configured, so the app runs without secrets.                                                                                                                                                                                                                                                                                                                        |
| Google Places       | Adapter with a stub. Live only when a key is present; the demo does not depend on it.                                                                                                                                                                                                                                                                                                                                           |
| Affiliate postback  | Endpoint and adapter exist. **Blocker found 2026-12-13:** ArabClicks requires a live site with real traffic, and Admitad requires a `mitgo-verification` meta tag on the registered domain — neither is satisfiable before the site is public. So v1's verified savings come from a signed test webhook driving the same code path, labelled as such, and a real network is enabled when there is a deployed site with traffic. |
| Partner feeds       | Interface only.                                                                                                                                                                                                                                                                                                                                                                                                                 |
| GASTAT CPI          | Out of v1.                                                                                                                                                                                                                                                                                                                                                                                                                      |

CI runs entirely against the stubs; no test requires a third-party key.

### D20 — Social ships in two phases, and the network is phase 2

The product is social by nature — a savings ledger is a status object, which is exactly what makes it shareable. But a feed is a second product, with its own cold start, moderation burden and privacy surface. Split:

**Phase 1 — social-shaped, no network:**

- The home rail is story-shaped: a horizontal run of offer cards near the user. It reads like a stories row without needing a friend graph.
- **Aggregate social proof** on results and offer detail: "142 people saved with this offer this week", "best offer in Riyadh tonight". One count over our own ledger — no friends, no consent surface, no moderation. A k-anonymity threshold applies: never render aggregate counts below k (e.g. k=10); below threshold show "people are saving with this offer". SEED-derived aggregate counts carry the demo-data badge (same honesty as G7 rows).
- **Share card**: "I saved SAR 240 this month", rendered as an image or link for Snapchat, WhatsApp and X. Outbound only. It is also the cheapest possible test of the hypothesis the social product rests on — that people want to show this.

**Phase 2 — the network:** friends, follows, a feed, comments, brand stories, blocking and reporting. Start when three things are true: users exist, share cards travel, and there is a budget for moderation. Brand stories additionally need the business self-serve flow (deferred item 7).

**Privacy rules binding both phases**, because money is not like photos:

- Never publish an amount without an explicit per-post choice; the default is private.
- No ranking of friends by spending, ever.
- Deletion propagates into anything already shared.

### D21 — An offer is an offer; eligibility is optional and content may be a flyer

Corrected by the owner on 2026-12-13. The product must not narrow to card-linked discounts: what matters is that something is on offer, and the requirement attached to it is an attribute, not a gate on the whole model.

- **Eligibility is one of three things**: `NONE`, `CARD`, `PROGRAMME`. An offer that requires nothing is first class, not a lesser cousin of a card offer.
- **Content may be a stated discount** ("20% off"), **a price** ("SAR 12.95"), **or a published catalogue** ("115-page flyer, valid until Thursday"). One `Offer` covers all three; `flyerUrl` and `flyerPages` are optional fields, not a separate entity, screen or import path.
- **`category` gains `GROCERY`.** v1 covers groceries, dining, shopping and entertainment.
- **The earlier "DISCOUNT vs CATALOGUE" split is dropped.** It described the shape of the data, not the promise to the user, and it would have forced two detail screens for one idea.

Data availability, separately: grocery chains publish their offers on flyer platforms of the D4D class and on their own sites, so the information exists — that is a sourcing question, not a scope question. Where a flyer is the only artefact, the offer is still an offer: it names the merchant, the window and the link. A row carries a stated discount, a price, a flyer, or a combination — never an empty offer. Flyer fields are specified in the seed contract (`flyer_url`, `flyer_pages`).

### D22 — Card eligibility is scoped, not product-only

Real bank offers say "any Riyad Bank card" or "SAB credit or Mada card", so `EligibilityRule` supports optional issuer/network/type scope fields (`cardIssuer`, `cardNetwork`, `cardType`) alongside exact `cardProduct`.

- **Matching semantics:** constraints are AND across non-empty fields, OR within a pipe-list value. A user matches through their `UserCard` → `CardProduct` issuer/network/type.
- **`cardProduct` stays** for exact product requirements.
- **`CARD` with no product and no scope** (current D2-5 rows) remains valid but does not match "only offers my cards unlock". The demo core must include scoped or product-resolvable `CARD` rows.
- **Seed contract:** gains `card_issuers`, `card_networks`, `card_types` columns. The catalogue must represent Mada/debit cards.

## What the seed run taught us

Three findings from building the first 56 rows changed decisions, so they belong here rather than in a side note.

**D16 — The offer lives at the merchant, and the merchant lives at its branches.** This is the core of the product, so it is stated once, precisely. An issuer's offer reads "20% off at Panda" or "30% cashback at Steakhouse"; it does **not** name a bank branch. The geography belongs to the _merchant_: every Panda store and every Steakhouse branch is a place where that card offer applies.

That gives the search its shape:

| Link                  | Cardinality | Carries                                                                           |
| --------------------- | ----------- | --------------------------------------------------------------------------------- |
| `Offer.merchant`      | one         | the brand the discount applies to                                                 |
| `Merchant` → `Branch` | one to many | every storefront, each with its own coordinates                                   |
| `Offer.branch`        | optional    | set only when the offer is itself branch-specific ("Lolivo, As Sulimaniyah only") |

So a user in Riyadh gets "20% off at Panda" **because a Panda branch is inside the radius**, shown with the distance to the nearest one. A null `Offer.branch` never means "nowhere" and never means "everywhere in the country" — it means **"at any branch of this merchant"**, and without a branch registry that offer has no place to appear at all. The earlier wording ("branchless") described the missing data and obscured the requirement: the gap is the branch registry, not the offer.

**D17 — Arabic fallback is a UI rule, not a data hope.** No English source published Arabic offer copy: 56 of 56 drafted rows have an empty `title_ar`. Either the `/ar/` pages are harvested in a second pass, or the UI renders the English title with an explicit "English only" marker. Silently showing an empty title in the Arabic UI is the one option that is not allowed.

**D18 — The branch registry is the load-bearing dataset, and building it is a pipeline stage.** The 56 drafted offers resolve to 49 merchants, and each merchant needs its branches in the target cities with real coordinates before the radius search has anything to find. Branch-registry priority is now the **23-city registry** (`cities.csv`): every registry city needs verified branches (registry-valid `city`, coordinates within 10 km of the city centre, non-blank `source_url`) for its CORE offers to be placeable under the nationwide foundation (D7). Three sources, in order:

1. **The offer page itself**, where it publishes a location — the ENTERTAINER `ld+json` carries `geo`, which is why those venues are already placeable.
2. **OpenStreetMap's Overpass API** for brand POIs. Tested 2026-12-13: one query per city returned 29 branches across 11 of the 49 merchants and all three cities — 17 in Riyadh, 6 in Jeddah and 6 in Dammam — including three each for Costa Coffee, Papa John's and Tim Hortons. TGI Fridays resolved within 30 m of the coordinates the ENTERTAINER page published, which is the cross-check that makes the source trustworthy. Free, no key, real coordinates. That measurement is the historical branch-registry baseline; the 2026-12-21 curation added the first Khobar branch, and the nationwide slice curates branches for every registry city that still lacks a verified branch, recording any unfillable city floor as a documented gap exception.
3. **Curated entry, then Google Places** for the remainder. 33 of the 56 offers still have no branch — mostly small cafés and boutiques with no OSM presence. Places is the paid fallback when curation does not scale.

**MapTiler geocoding is not the tool for this, and the test proves it.** Asked for 49 brand names it resolved 10, and most matches were wrong ("Al-Salman Optics" → آل سلمة, "Tim Hortons" → الرياض, "Oxygen" → a pharmacy). It is an address geocoder. Keep it for turning a known address into coordinates and for the map itself — never for discovering which branches a chain has.

No branch data means no demo, so this is scheduled as work in its own right, not as enrichment bolted onto import.

**D19 — Every offer carries a channel.** `IN_STORE`, `ONLINE` or `BOTH`. A bank page that says "branches and website" unlocks both; a FARFETCH offer unlocks only the web. An `ONLINE`-only offer has no radius, so it must never consume a distance slot in a "near me" list — it belongs in a separate group, or it dilutes the one promise the product makes.

## Delivery sequence

This is five subsystems, not one — eight delivery slices. The consumer core is split into 3a (public browse) and 3b (identity and ledger), with 3a.5 (offer lifecycle foundation) and 3a.6 (offer map view) sitting between them: the data backbone is settled before the ledger and calendar build on retirement and freshness semantics, and the driving map view extends the browse surface without touching the ledger. Each ships working, testable software on its own, and each gets its own step-level implementation plan once this design is approved — one plan per slice, so a reviewer can reject one without reopening the others.

| #    | Plan                           | Delivers                                                                                                                                                                                                                                                                                                                                                                    | Depends on      |
| ---- | ------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------- |
| 1    | **Foundation**                 | `mfg` generated from its JDL app config, gateway microfrontend wiring, PostGIS container, the 13 entities via the entity sub-generator, admin-only CRUD, ports 8085/9005 in `kill:all`, build and tests green                                                                                                                                                               | —               |
| 2    | **Offer pipeline**             | CSV importer with upsert and withdrawal, the branch registry (source coordinates, OSM, curation) that makes merchant offers placeable, the search API that resolves offers through merchant branches, online-offer grouping, eligibility filtering, and the contract test for `sourceUrl`/`lastVerifiedAt`                                                                  | 1               |
| 3a   | **Consumer browse**            | public read surface with rate limiting and enumerated allowlist contract test, `ROLE_ADMIN` lockdown of generated entity endpoints (first task) + 403 matrix test, intent chips/refine, results list, offer detail, no-location default paint + city/location picker, Arabic fallback rule, functional PostGIS `ST_DWithin` Testcontainers test (result set + GiST EXPLAIN) | 2               |
| 3a.5 | **Offer lifecycle foundation** | the deferred-backlog P0 data backbone: governance ADR revising the no-schedule/freshness/`EXPIRED` invariants, gateway anonymous public-browse allowlist, transactional per-offer import + import lock, materialized expiry/withdrawal + soft archive/history, scheduled DB-locked ingestion skeleton behind `SourceAdapter` + read-time freshness TTL                      | 3a              |
| 3a.6 | **Offer map view**             | card/map view toggle on the landing page and browse-all-offers page (cards default, last choice remembered), MapLibre GL JS + MapTiler map with plain-OSM raster fallback, live-GPS vehicle marker, nearby-offer pins at branch coordinates with popups linking to offer detail, branch `latitude`/`longitude` added to the nearby `OfferSummary` response                  | 3a              |
| 3b   | **Identity and ledger**        | auth-on-first-commitment with server-issued cookie-bound anon key, merge endpoint + merge test matrix, plan→confirm→savings ledger with `CommitmentItem.outcome` state machine/idempotent confirm, budget envelope, aggregate social proof with k-threshold/demo badge, bounded credits                                                                                     | 3a, 3a.5        |
| 4    | **Calendar and timing**        | sale seasons, recurring windows, the month view with planned occasions, and the `buy now` / `wait until` / `unknown` answers with confidence                                                                                                                                                                                                                                | 3b              |
| 5    | **PWA, metering and polish**   | installable PWA with offline cache, usage metering and entitlements with graceful degradation, the share card, accessibility pass                                                                                                                                                                                                                                           | 2, 3a, 3a.5, 3b |

Plan 1 is the only one that can start before the seed dataset is complete; plans 2, 3a, 3a.5, 3a.6 and 3b exercise the 44 calibration rows already committed.

## Deferred architecture backlog — Plan 3a.5 (offer lifecycle)

Pinned 2026-12-19 from the Plan 3a (`feat/mfg-consumer-core`) readiness review and promoted into the Delivery sequence as slice **3a.5 — Offer lifecycle foundation**, ordered after Plan 3a and before Plan 3b — 3b's commitment "offer no longer available" state and Plan 4's timing both build on retirement and freshness semantics, and Plan 5's offline cache cannot stay trustworthy without them. The P0 scope below was that slice's backlog; **status: planned and in implementation on 2026-12-20** (`docs/superpowers/plans/2026-12-20-mfg-offer-lifecycle.md`), with the owner questions settled and the governance rules revised in `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md`.

**Verdict.** The data model and serving core are solid for a one-shot curated snapshot and should not be rebuilt: `(source_tier, offer_key)` identity, provenance fields, the CORE/BACKGROUND serving guard, the shared read-time `EXPIRY_FILTER`, tier-scoped withdrawal with rejected-row protection, the PostGIS/eligibility model, and the functional test suite. The continuous-lifecycle layer is what is missing: no automated fetch/scheduler/source adapters, no freshness enforcement, no materialized expiry/withdrawal/archive history, non-atomic per-offer import, and no anonymous public browse path at the gateway.

Two findings are defects against contracts already shipped, not new scope, and should be fixed with or immediately after 3a regardless of when 3a.5 is planned:

- **Gateway anonymous browse.** `gateway/src/main/java/com/okta/developer/gateway/config/SecurityConfiguration.java` requires authentication for `/services/**`; the browse UI is unauthenticated and calls `/services/mfg/api/**`, so the consumer path is blocked at the edge despite `mfg`'s public allowlist. Add explicit `permitAll` for `/services/mfg/api/offers/nearby` and `/services/mfg/api/public/**` after confirming runtime 401 and rate-limit coverage.
- **Transactional child replacement.** The design claims atomic per-offer replacement of `OfferWindow`/`EligibilityRule`, but `OfferImportService.replaceChildren` deletes and re-inserts via separate R2DBC calls with no transaction. A crash or concurrent import between delete and insert leaves an offer with no windows, which `EXPIRY_FILTER` treats as always valid (immortal). Wrap upsert + children in one transaction, serialize concurrent imports, and add an IT for the failure mode.

### P0 — before any real continuous use (and before 3b planning)

- **Governance ADR.** Consciously revise the "never a schedule" rule (this design's offer-pipeline rules and `mfg/AGENTS.md`), the "freshness is a write-time guarantee only" rule, and "`EXPIRED` is never written", in favour of a locked, observable lifecycle scheduler, read-time freshness TTL, and materialized expiry timestamps while keeping the read-time `EXPIRY_FILTER` as the display safety net. Keep "no offer row is deleted" — archival is soft.
- **Materialize lifecycle truth + soft archive.** Additive `expired_at`, `withdrawn_at`, `last_seen_at` columns; a locked reconciliation job writes `EXPIRED` when all windows are in the past and stamps withdrawal; append-only `offer_status_history`. A separate archive table and hard purge are rejected for now (FK references from commitments/savings; "archived" stays soft until an owner retention decision).
- **Continuous ingestion skeleton + freshness guard.** A scheduled, DB-locked, observable job behind the existing `SourceAdapter` seam; file-drop CSV is the first automated source until real feed accounts exist. Persist run records and rejected rows (DB-backed checkpoint), retries/backoff, lifecycle metrics, and fix `OfferImportRunner` so a successful withdrawal-only run does not exit 1. Add a read-time freshness guard: CORE offers require `valid_to` or hide once `last_verified_at` exceeds an owner-set TTL (no window or open-ended `valid_to` must not mean "forever"). Owner dependencies: production dataset and affiliate/partner accounts.

### P1 — after the P0 skeleton

- Real affiliate/partner/card-network adapters behind `SourceAdapter` (auth, per-source cursor, rate-limit respect) once accounts exist.
- Registry import through the admin path and a DB-backed `card_key` reference index instead of classpath `seed/` CSVs.
- Pagination/cursor for `/api/offers/nearby` and the browse UI (online group paged separately).
- Search: `pg_trgm` GIN + `unaccent` + Arabic normalisation; defer a search engine.
- Enforce weekday/time-of-day windows and pin UTC vs Asia/Riyadh semantics; resolve the multi-window detail-semantics open question.
- Re-verification loop + per-source freshness SLA + automatic withdrawal for dead feeds.
- Admin ops filters (status/tier/expired/stale), persisted import runs/rejections, lifecycle metrics/alerts; persist or remove dropped contract fields (`external_id`, `notes`).

### P2 — later

- Retention/purge policy only after an owner decision (soft archive first).
- Cache hot nearby/catalogue responses after pagination/search land.
- Anonymous quotas/API keys, ShedLock/leader election if `mfg` runs multiple replicas, worker separation only if scheduling becomes a contention point, production-dataset onboarding and dev faker cleanup.

### Owner questions to settle before the P0 slice is planned

**Settled 2026-12-20** (recorded in `docs/superpowers/specs/2026-12-20-mfg-offer-lifecycle-adr.md` § Owner decisions): hourly file-drop CSV first source; soft archive only (no archive table, no purge); 7-day read-time freshness TTL for CORE offers; anonymous browse already permitted at the gateway by PR #32; weekday/time-of-day windows informational only; single `mfg` replica with PostgreSQL advisory locks.

1. Which real sources and what cadence; is scheduled file-drop CSV acceptable until accounts exist?
2. Does "archived" mean soft history (status + timestamps), a separate archive store, or purge after a retention period?
3. Freshness SLA: maximum days unverified for CORE offers, and are offers without `valid_to` allowed only with a TTL?
4. Must public browse work anonymously through the gateway?
5. Are weekday/time-of-day windows redeemability constraints (hide outside hours) or informational?
6. Expected scale, multi-replica plans for `mfg`, and production-dataset owner/timing.

**Runtime checks to confirm when this slice starts:** anonymous nearby call currently returns 401 at the gateway; a crash/concurrent-import IT proving the windowless-immortal failure mode; no-window/open-ended offers serving indefinitely end-to-end; withdrawal-only runner exit code; admin import cannot resolve a card product absent from the classpath seed; `valid_to` following-day-midnight-exclusive vs Asia/Riyadh off-by-one under time-of-day enforcement.

## Plan 3a.6 — Offer map view (pinned)

Pinned 2026-12-19 at the owner's request during the Plan 3a (`feat/mfg-consumer-core`) review and promoted into the Delivery sequence as slice **3a.6 — Offer map view**, ordered after 3a.5 and before 3b — it extends the 3a browse surface and needs no ledger or lifecycle work, so it can be planned once Plan 3a merges. It implements D11's map half for nearby results: **list-first stays the default; the map is one tap away.** D11's choice of **MapLibre GL JS + MapTiler tiles** (already-recorded architecture, not Google Maps) and the plain-OSM raster fallback when no MapTiler key is configured are fixed inputs. Route/corridor search ("along the way home") stays deferred to v1.5/post-v1; this slice shows offers near the driver's live position only.

**Intent.** A driver opens MFG and flicks the offers view from cards to map: the map shows the user's vehicle on a road basemap, with the nearby offers pinned where their branch is, and tapping a pin surfaces the offer. Cards remain the default on first visit (D11 anti-goal: no map-first UI that bills a map load on every open).

### Scope (deliverables)

- **View toggle on both offer surfaces.** Landing (`UserHome`) and browse-all-offers (`BrowseResults`) each get a two-state cards/map toggle; cards stay the initial/default view on first visit, and the last chosen view is remembered per device (localStorage alongside the existing city key). Toggle state is accessible (segmented control/radio with labels) and i18n keys live in both `en` and `ar-ly`.
- **Map component.** New `OfferMap` component using MapLibre GL JS with a MapTiler style; when no MapTiler key is exposed it falls back to a plain OSM raster style so the app still runs without secrets (D11, owner TODO MapTiler key). Map centres on the active browse location: picked city centre, manual location, or live geolocation.
- **Vehicle marker + live position.** While the map view is active, use `navigator.geolocation.watchPosition` (not one-shot) to keep the vehicle marker at the user's current position, with heading when the browser supplies it. The watch stops when the map view unmounts or the user switches back to cards; a recentre control returns to the vehicle. If permission is denied/unavailable, show the city-centre map with the existing non-error location state (no blocking dialog).
- **Offer pins + popup.** Nearby offers with branch coordinates render as pins; tapping a pin opens a popup/sheet with the offer summary (title, merchant, distance, eligibility/unlock text — reusing the `ResultCard` content) and a tap-through to the existing offer detail route. `ONLINE`-only offers are never pinned (D19: no branch/distance, never competes on distance) and remain in the card view / a non-map list.
- **Nearby API contract.** Extend `OfferSummary` in the nearby response with the branch's `latitude` and `longitude` (nullable; null for `ONLINE`-only offers) so pins render from the single existing `/api/offers/nearby` call — no per-offer detail fetch and no new endpoint. Mirror in the TypeScript `NearbySearchResponse` types, and cover the DTO mapping with a test.
- **No metering in this slice.** `map_session` metering stays Plan 5 (D10); the OSM raster fallback keeps unkeyed/dev environments cost-free.

### Non-goals

- Route/corridor search, "along my route", turn-by-turn navigation and background location tracking (post-v1, D11/v1.5).
- A map-first default or a map on every page (D11 anti-goal; success measure "share of sessions that never load the map").
- Pinning online-only offers, admin entity maps, or Places/geocoding changes.
- Google Maps SDK/tiles.

### Builder calls

- Map style choice within MapTiler and the exact OSM raster fallback style URL; simple marker clustering is optional if a 50-offer result feels crowded.
- Popup vs bottom-sheet presentation for a selected pin; keep the popup content identical to `ResultCard` values so no copy is hardcoded.

**Verification when planned:** Vitest for toggle state/persistence and the map component with MapLibre mocked (pins from fixture, online excluded, popup opens detail, watch start/stop); backend test that nearby `OfferSummary` carries branch coordinates and online offers carry null; both `en`/`ar-ly` keys present (missing-key test); prettier/lint/build green. Cypress/e2e covers the toggle and pin popup with the map canvas stubbed or tiles ignored; no test asserts on live map tiles.

## Serving and performance

- Results come from the database, not from a map or search API. The query resolves in this order: bounding-box prefilter on `Branch`, `ST_DWithin` to the radius, then the offers that apply at each surviving branch — offers pointing at that branch directly, plus merchant-wide offers whose merchant has a surviving branch — then fit scoring in the application. `ONLINE`-only offers form a separate group and never compete on distance.
- Fit score inputs: distance, eligibility match, price against envelope headroom, preference weight, time-window validity, and discount against `originalPrice` — used only when `sourceUrl` and `lastVerifiedAt` back it, capped so it cannot dominate the ranking, and contributing zero when absent. Never a guessed baseline. When prices are absent the discount input is zero — vacuous — until prices exist; the e2e asserts deterministic ordering on the demo fixtures and states why.
- Anonymous requests never carry an envelope amount (D6): envelope headroom is empty for anonymous visitors, so the plan-against-envelope input contributes nothing until the visitor signs in.
- A result page must render from cache when the network is poor; the demo target is first useful result under 60 seconds from cold open, including intent capture, measured on the D5 no-location/denied path (default city centre, manual location picker visible).

## Testing

- **Backend**: unit tests for scoring, eligibility and the ledger's arithmetic; integration tests for PostGIS queries with Testcontainers on the `postgis/postgis` image; a contract test for the ingestion rule (no servable offer without `sourceUrl` and `lastVerifiedAt`).
- **PostGIS functional test (Plan 3a)**: a `ST_DWithin` Testcontainers test with known-distance fixtures asserting the result set and GiST index use via `EXPLAIN`; it replaces the Foundation placeholder test and is owned by Plan 3a.
- **Merge matrix**: fresh key, second device, replay after tombstone, conflicting envelope (server rows win), and concurrent merges (first-writer wins).
- **403 matrix**: derived by test from the generated resource classes — any non-admin authenticated token on generated entity endpoints returns 403; unauthenticated requests return 401 everywhere except the enumerated allowlist.
- **Arabic-locale e2e**: every offer title is non-empty or carries the D17 "English only" badge (per the D2-6 gate).
- **Seed CORE contract test**: derives `CORE` rows from `dataset_tier`, asserts the strict source rules and demo-core quotas (see the seed contract).
- **Webapp**: Vitest for the surfaces; the federation contract spec derives expected exposures from generated sources, per repo convention.
- **e2e**: Cypress for the single path that matters — open → intent → result → plan → confirm → ledger increments.
- **Fixtures**: a fixed seed dataset with known expected savings, so the ledger e2e asserts a known number against fixed seed fixtures rather than a shape.

## Rollout

- **Demo**: 23-city nationwide foundation, three categories, two accounts, labelled demo data, real affiliate links where they exist; Riyadh is the default UI city and Khobar the owner's hands-on test city.
- **First real users**: all 23 registry cities (Khobar is the owner's hands-on test city) — per-city floor coverage decides whether a radius search returns useful results; density expansion beyond the floor remains later work.
- **Rollout prerequisite**: Keycloak must be on a public HTTPS hostname before external demo users can log in — the `keycloak:9080` hosts-entry setup is dev-machine-only; verify login inside installed-PWA standalone display mode in Plan 5.
- **Success measures**: first useful result under 60 s; ≥3 relevant offers per query; commitment rate per session; confirmation rate per resolved commitment; verified share of claimed savings; share of sessions that never load the map.

## Deferred (post-v1), in the order they should be picked up

1. Watchlist and price timing — unlock when ≥90 days of first-party price history exists.
2. Subscription billing and the paywall UI.
3. Subscription audit ("you're paying for six, keep two").
4. Partner redemption verification.
5. Corridor search.
6. Conversational Ask.
7. Business self-serve listing.
8. Household accounts (shared envelopes, multiple adults).
9. Production density beyond the 23-city nationwide foundation (250–400 row catalogue, live feeds and additional source domains).
10. The social network — friends, follows, feed, comments, brand stories, moderation. See D20 for the trigger.

## Left to the builder

- Exact fit-score weights and their tuning method; the design fixes the inputs, not the arithmetic.
- Whether `CommitmentItem` carries planned price or the offer's price; the ledger only needs the resolved amount.
- The i18n namespace layout for a fifth app. Offer copy is data and must not live in translation files.
- The importer's CSV column contract, and who signs off a row before it goes live.
- The affiliate programme list still needs verification before the affiliate adapter is written: several entries are well known but were not confirmed in the research, and `amazon.sa` Associates in particular is ambiguous.
- The precise MapTiler style, and the fallback when a tile request fails.
- How the cold demo account is reset between demos.
- Which offers form the per-city CORE floor and the branch curation for the 23-city registry are tasks of the nationwide offer-data readiness slice (`docs/superpowers/specs/2026-12-22-mfg-nationwide-offer-data-design.md`).

## Owner TODOs (none block implementation)

Decided 2026-12-13: the **builder drafts the demo seed dataset**; the owner supplies the production dataset later, in the importer's CSV contract. That resolves the last open question, so it is a TODO rather than a blocker.

- [ ] Supply the production seed dataset in the contract written alongside this design (`2026-12-13-mfg-seed-contract.md`). The draft rows under `2026-12-13-mfg-seed/` are the worked example and calibration set.
- [ ] Open an affiliate account (ArabClicks or Admitad) so the postback adapter runs live instead of stubbed. This needs the owner's identity and payout details, so it cannot be done on their behalf.
- [ ] Create a MapTiler account and put the key in the environment. The app runs without it on the plain-OSM fallback.
- [ ] Optional: a Google Places key, only if Arabic place search proves visibly weak.
- [ ] Put Keycloak on a public HTTPS hostname for external demo users (the dev `keycloak:9080` hosts entry is not sufficient); verify login inside an installed PWA in Plan 5.
