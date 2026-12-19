# MFG Delivery Timeline

**Purpose:** the running chronological record of the `mfg` app's plan history — events, decisions, status and deferrals — from the 2026-12-12 design through the current state of the main delivery sequence. Product rationale lives in the design spec; implementation steps live in the plans; this file is the index and state snapshot.

**How to maintain:** update after every phase/slice completion of the main delivery sequence (and after any follow-up that changes slice scope or deferrals). Record the date, phase status, commit(s), decisions settled or superseded, deferrals added or changed, and the retrospective entry link. Keep the status table and `mfg/AGENTS.md`'s delivery-timeline rule consistent with the design spec and slice plans before closing a phase.

## Slice status (as of 2026-12-19)

| #    | Slice / plan                                                               | Status                                                 | Evidence / notes                                                                                                             |
| ---- | -------------------------------------------------------------------------- | ------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------- |
| 1    | Foundation — `docs/superpowers/plans/2026-12-13-mfg-foundation.md`         | Implemented                                            | Plan `b108e81`; merged PR #26 `a88a930` (2026-12-13); follow-ups PR #27 `cc0d137` (2026-12-14)                               |
| 2    | Offer pipeline — `docs/superpowers/plans/2026-12-14-mfg-offer-pipeline.md` | Implemented                                            | Plan `7d38f48`, decisions `fca4200`; merged PR #28 `17a146e`, PR #29 `0474ee2` (2026-12-15)                                  |
| 3a   | Consumer browse — `docs/superpowers/plans/2026-12-18-mfg-consumer-core.md` | Implemented on branch `feat/mfg-consumer-core`         | Plan `d6f1313` (2026-12-18); implementation `bef0769` … `83c817f` (2026-12-18), `e610011` (2026-12-19); not merged to `main` |
| 3a.5 | Offer lifecycle foundation                                                 | Pinned 2026-12-19 — backlog only, not planned or coded | Deferred-backlog section in design spec is an **uncommitted** worktree change (2026-12-19); promoted between 3a and 3b       |
| 3b   | Identity and ledger                                                        | Not planned yet                                        | Depends on 3a and 3a.5                                                                                                       |
| 4    | Calendar and timing                                                        | Not planned yet                                        | Depends on 3b                                                                                                                |
| 5    | PWA, metering and polish                                                   | Not planned yet                                        | Depends on 2, 3a, 3a.5, 3b                                                                                                   |

Branch base on `main`: `0474ee2` (2026-12-15). Additional 2026-12-19 work on this branch: role-aware `/mfg` landing (`c186a41` docs + `6139ab3` … `0114e1b` implementation). No retrospective entry exists yet for Plan 3a or the role landing.

## Chronological timeline

### 2026-12-12 — Design spec authored

- `docs/superpowers/specs/2026-12-12-mfg-design.md` dated 2026-12-12 (initial commit `3b70f51`, 2026-12-13: "docs(mfg): design for a Saudi offer-discovery finance companion"). Fixes `mfg` microservice + gateway federation remote, PostGIS storage, 13-entity v1 domain model, D1–D15, goals G1–G7, non-goals, anti-goals and constraints.

### 2026-12-13 — Seed contract, decision commits, Plan 1 Foundation

- Design decisions/research recorded in commits: `b0d0cee` (D5 — home opens on nearby offers; intent is a button, not a gate), `1fc164f` (offer-location model, D16), `01b500c` (branch registry + demote MapTiler geocoding, D18), `e16bd69` (D20 — social split into phase 1 and deferred network), `c6edbd8` (D21 — an offer is an offer; eligibility optional, groceries in v1), `cb7f804` (12 STC Bank offers from scripted parse), `26cee9c` (which offer sources work).
- `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md` + calibration set under `docs/superpowers/specs/2026-12-13-mfg-seed/` committed `6a0a71e`.
- Delivery sequence split into independently testable plans in `05254e8`.
- Plan 1 `docs/superpowers/plans/2026-12-13-mfg-foundation.md` committed `b108e81`.
- Foundation implementation on `feat/mfg`, including `a3ca220` (register `mfg` as gateway microfrontend remote), `df074f1` / `6354ba4` / `3a3ed06` (gotchas/microservice setup); merged PR #26 `a88a930`.
- Retrospective entry recorded: `2d923c8` — `2026-12-13 · Plan 11 · mfg-foundation`.

### 2026-12-14 — Plan 2 Offer pipeline, settled decisions, retro

- Plan 2 `docs/superpowers/plans/2026-12-14-mfg-offer-pipeline.md` committed `7d38f48`.
- Plan 2 decisions recorded in `fca4200` into design spec and seed contract: D2-1…D2-6.
- Implementation on `feat/mfg-offer-pipeline`: `1c01149` (Gradle import entry point + import convention in `mfg/AGENTS.md`), `39a917a` (classpath key index; required merchant/title columns), `5cd92e9` (rejected keys not withdrawn; one rule per card), `ea31033` (serve only within window; scope registry assertions), `388fea6` (purify shared Testcontainer), `440e8f4` (format package.json); merged PR #28 `17a146e` (2026-12-15) and PR #29 `0474ee2` (2026-12-15), after `3395a3a` (merge main) and `37c680d` (retro skill tightening).
- Retrospective entry recorded `5bec2f5` — `2026-12-14 · Plan 12 · mfg-offer-pipeline`.
- Follow-up branch `feat/mfg-foundation-followups` recorded `d62053d`; merge `cc0d137` PR #27 (2026-12-14); ready lessons deferred on owner decision `38ec271`.

### 2026-12-15 — Document amendments

- Seed contract revised 2026-12-15: demo core section (12–15 CORE offers, Riyadh + Khobar focus, quotas, known data issues before CORE).
- Design spec amended 2026-12-15: D6 anonymous-first identity/merge/quotas, D14 admin-only enforcement, D17/D18, D21 grocery/flyer, D22 scoped card eligibility, split of consumer core into 3a/3b, functional PostGIS test owned by 3a. Plans 1 and 2 each gained "Post-implementation amendments (2026-12-15)".
- These amendment texts are committed in `81a9e60` (2026-12-18), at the base of `feat/mfg-consumer-core`.

### 2026-12-18 — Plan 3a Consumer browse

- Plan `docs/superpowers/plans/2026-12-18-mfg-consumer-core.md` committed `d6f1313`.
- Implementation commits on `feat/mfg-consumer-core`:
  - Access control / API: `bef0769` (generated endpoints locked to `ROLE_ADMIN` + derived matrix test), `e350f6a` (enumerated public GET allowlist), `5c6826e` (trusted-proxy-aware token-bucket rate limiting), `11c7970` (functional `ST_DWithin` + GiST proof), `d8565a1` (dataset tier + D22 scoped card eligibility schema/importer), `6236159` / `9f152b2` (dataset tier through DTO/CRUD), `b4df82c` (44-column offer seed header), `3cb9bad` (CORE-only browse filters + public detail/catalogue APIs).
  - Seed curation: `c583516` (curated Riyadh/Khobar CORE seed + derived contract test), `854ed85` (repair seed evidence notes and known data issues).
  - Frontend: `84fd1ec` (public browse remote + unguarded gateway route), `6b78ec1` (browse API client, slice, location/intent helpers, i18n), `a527b28`, `3c0bb3e` (results screen), `e0f9ff1`, `f471aff` (offer detail + D17 English-only fallback badge), `6734045`.
  - E2E and follow-ups: `1c23fe8` (Cypress anonymous browse + Arabic fallback), `3629e70`, `c810b68`, `c053b46`, `83c817f`.

### 2026-12-19 — Role-aware landing, 3a cleanup, Plan 3a.5 pinned

- `e610011` — refactor(mfg): simplify Home component and update routing in tests.
- `c186a41` — role-aware landing design, mockups and plan (`docs/superpowers/specs/2026-12-19-mfg-role-landing-design.md`, `docs/superpowers/plans/2026-12-19-mfg-role-landing.md`, PNGs, HTML/CSS mockups).
- Implementation: `6139ab3` (landing menu links: `authorities: ['ROLE_ADMIN']` on generated entity links + public "Browse offers" link + `ar-ly/landing.json`), `49c89ca` (gateway card menu filters links by authority), `4e0e576` (admin operations landing), `7e392d8` (user finance-companion landing), `7e9763b` (route `/mfg` landing by role).
- Follow-ups: `c38556a` (EntitiesMenu header admin-only), `0114e1b` (UserHome separate nearby/online state).
- **Uncommitted (2026-12-19):** design spec gains "Deferred architecture backlog — Plan 3a.5 (offer lifecycle)" and promotes slice **3a.5 — Offer lifecycle foundation**; header "Amended:" bumped to 2026-12-19. Not yet committed; leave the worktree edit intact.

## Decisions register (by source and date)

- **Design spec D1–D22** (`docs/superpowers/specs/2026-12-12-mfg-design.md`): D1 shape (microservice + federation remote), D2 PostgreSQL + PostGIS (no JSONB), D3 13 v1 entities, D4 radius default 10 km / max 50 km, D5 home opens on offers immediately, D6 anonymous-first surface + server-issued anon key + idempotent merge + soft anonymous quotas / hard per-IP buckets, D7 data tiers and hard `sourceUrl` + `lastVerifiedAt` rule / no deletion / no schedule, D8 timing signal ladder, D9 answer surface not chatbot, D10 subscription seam/metering, D11 MapLibre + MapTiler, D12 PWA post-generation, D13 anti-scope wording/affiliate marker, D14 generated entity screens admin-only, D15 live v1 integrations, D16 offer at merchant / merchant at branches, D17 Arabic fallback UI rule, D18 branch registry as pipeline stage + OSM Overpass, D19 every offer has a channel, D20 social two phases, D21 offer is an offer (eligibility optional, flyers, GROCERY), D22 scoped card eligibility (issuer/network/type; amended 2026-12-15).
- **Seed contract decisions** (`docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, 2026-12-13, revised 2026-12-15): non-negotiable rules (specific `source_url`, `last_verified_at` as transcription date, no invented offers, prices as advertised, ISO 8601 / `Asia/Riyadh`, stable `offer_key`), validation rules including `MISSING_CITY` and `CORE` strictness, three card-eligibility paths (D22), demo core quotas (2026-12-15).
- **Plan 1 Foundation** (`docs/superpowers/plans/2026-12-13-mfg-foundation.md`): one JDL creation pass for app config + all 15 generator entities, PostGIS `postgis/postgis:18-3.6`, ports 8085/9005, gateway wiring; amendments (2026-12-15) assign functional PostGIS `ST_DWithin` test to Plan 3a.
- **Plan 2 Offer pipeline** (`docs/superpowers/plans/2026-12-14-mfg-offer-pipeline.md`): D2-1 upsert key `(source_tier, offer_key)` (supersedes D7's `(sourceTier, externalId)`), D2-2 import the real 56-row dataset, D2-3 nearby search as authenticated `GET /api/offers/nearby` (public surface/rate limiting/UI to Plan 3a), D2-4 branch coverage accepted as-is (29 branches; historical snapshot not a demo-core requirement), D2-5 `CARD` with empty `card_keys` accepted with `CARD_WITHOUT_CARD_KEYS`, D2-6 empty Arabic accepted with `MISSING_ARABIC` and never invented (gate: no consumer screen claims fully bilingual until Arabic offer copy is curated).
- **Plan 3a Consumer browse** (`docs/superpowers/plans/2026-12-18-mfg-consumer-core.md`): 8 settled decisions — single ordered public GET allowlist; matcher order (public GET → `/api/admin/**` → generated `/api/<entity>/**` → `/api/**`); D22 pipe-list storage/matching; `dataset_tier` `CORE|BACKGROUND` with only `CORE` `ACTIVE` non-expired offers served; browse filters (`categories`, `q`, `cardProductIds`; chips Eat → DINING+GROCERY, Fun → ENTERTAINMENT, Shop → SHOPPING); rate-limit defaults (`capacity=60`, `refill-per-second=1.0`, empty `trusted-proxies`, 429 problem+json with `Retry-After`/`RateLimit-*`); real curated CORE seed research; frontend `./browse` expose and `/mfg/browse/*` mounted before `/mfg/*`.
- **Role landing** (`docs/superpowers/specs/2026-12-19-mfg-role-landing-design.md`, `docs/superpowers/plans/2026-12-19-mfg-role-landing.md`): `/mfg` branches by role — `ROLE_ADMIN` → admin operations landing, `ROLE_USER` → user finance-companion landing, anonymous → redirect to `/mfg/browse` (unchanged); role metadata (`authorities?: string[]`) on landing menu links and gateway card-menu filtering; no backend/API changes; admin entity shortcuts derive from generated `entities/menu.tsx`; admins without `ROLE_USER` out of scope (guards unchanged).
- **Plan 3a.5 backlog** (`docs/superpowers/specs/2026-12-12-mfg-design.md`, uncommitted 2026-12-19): pinned deferred architecture backlog; no slice decisions settled yet.

## Deferred / parked register

- **Post-v1 deferred list (in pickup order)** — design spec: (1) watchlist and price timing (≥90 days first-party price history), (2) subscription billing and paywall UI, (3) subscription audit, (4) partner redemption verification, (5) corridor search, (6) conversational Ask, (7) business self-serve listing, (8) household accounts, (9) cities beyond Riyadh/Khobar, (10) social network (trigger in D20).
- **Owner TODOs (none block implementation)** — design spec: production seed dataset in the seed contract, affiliate account (ArabClicks/Admitad) for live postback, MapTiler account/key environment, optional Google Places key if Arabic place search is weak, public HTTPS Keycloak hostname for external demo users (verify login in installed PWA in Plan 5). Decided 2026-12-13: builder drafts the demo seed; owner supplies production dataset later.
- **Left to the builder** — design spec: fit-score weights, ledger planned-vs-offer price, i18n namespace layout, CSV contract sign-off, affiliate programme verification, MapTiler style/fallback, cold demo account reset, demo-core selection + Khobar branch curation (Plan 3a seed tasks).
- **Plan 2 deferrals/carve-outs:** public read surface, rate limiting and UI moved from Plan 2 (D2-3) to Plan 3a (landed); D2-4 branch coverage not fixed in Plan 2; D2-5/D2-6 accepted warnings; functional PostGIS test deferred to Plan 3a (now `11c7970`).
- **Plan 3a deferrals and open questions** (`2026-12-18-mfg-consumer-core.md`): soft per-key anonymous quotas → 3b / Plan 5 once anon keys exist; no anonymous writes, anon-key issuance or merge endpoint in 3a → 3b; no fit score beyond existing ordering; no map-first UI; no PWA work → Plan 5; auth-aware public browse UI (signed-in user reusing authenticated chrome on `/mfg/browse`) → 3b / Plan 5. Owner dependencies/open questions: live seed facts and quota sign-off, trusted-proxy value for the deployment/compose stack, chip mapping for grocery flyers (Eat vs Shop), gateway public-route ownership, detail expiry semantics, `CardProduct` field naming/casing, Cypress stack prerequisites.
- **Role landing non-goals:** not building auth-on-first-commitment, card linking, budget-envelope editing, savings ledger, calendar or social proof (later plans); no stats/count APIs; no change to `/mfg/browse` or generated entity screens/routes/menu.
- **Plan 3a.5 — Offer lifecycle foundation backlog** (design spec, uncommitted 2026-12-19):
  - Immediate defects against shipped contracts, to fix with or shortly after 3a: **gateway anonymous browse** (`gateway/.../SecurityConfiguration.java` requires auth for `/services/**`, blocking unauthenticated `/services/mfg/api/**`; needs explicit `permitAll` for `/services/mfg/api/offers/nearby` and `/services/mfg/api/public/**`) and **transactional child replacement** (`OfferImportService.replaceChildren` deletes/inserts without a transaction; crash/concurrent import can leave an offer with no windows and `EXPIRY_FILTER` treats it as always valid).
  - **P0:** governance ADR revising "never a schedule", "freshness is a write-time guarantee only" and "`EXPIRED` is never written"; materialize lifecycle truth (`expired_at`, `withdrawn_at`, `last_seen_at`, `offer_status_history`) + soft archive; continuous ingestion skeleton behind `SourceAdapter` with DB-locked scheduled job, run/rejected-row persistence, lifecycle metrics, withdrawal-only exit-code fix, read-time freshness TTL.
  - **P1:** real affiliate/partner/card-network adapters; registry import via admin path + DB-backed `card_key` index; pagination/cursor for nearby + browse UI; `pg_trgm`/`unaccent`/Arabic search; weekday/time-of-day enforcement + UTC vs `Asia/Riyadh` semantics; re-verification loop/SLA/dead-feed withdrawal; admin ops filters, persisted import runs, lifecycle metrics/alerts, dropped contract fields (`external_id`, `notes`).
  - **P2:** retention/purge policy after owner decision; cache hot responses after pagination/search; anonymous quotas/API keys, ShedLock/leader election if multi-replica, worker separation, production-dataset onboarding, dev faker cleanup.
  - **Owner questions before P0 planning:** sources/cadence and file-drop CSV acceptability; meaning of "archived"; freshness SLA and TTL for offers without `valid_to`; must public browse work anonymously through the gateway; weekday/time windows redeemability vs informational; expected scale, replica plans, production-dataset owner/timing. Runtime checks to confirm when the slice starts are listed in the design section.

## Retrospectives summary

Source: `docs/superpowers/retrospectives.md`.

- **2026-12-13 · Plan 11 · mfg-foundation:** "The sixth application went from JDL to a wired, PostGIS-backed, bilingual microfrontend, and every generator trap it exposed is now written down." Went well: reuse the reference app's sign-in redirect fix; dry-run JDL; register remote before routes exist; prove PostGIS with real queries; record generator traps in `mfg/AGENTS.md` beside existing facts. Continue: generate a new service and its entities in the same JDL pass; diff against a reference app before porting the shell; verify delegated workstreams with commands. Stop: chained `node -e` one-liners in PowerShell; treating a JDL languages list as proof the Arabic bundle exists.
- **2026-12-14 · Plan 12 · mfg-offer-pipeline:** "The mfg service gained the whole offer pipeline … verified by 323 integration tests and 120 unit tests, with a heavy review's one Critical and six Important defects fixed test-first." Went well: full-suite run caught 78 failures missed by targeted runs (shared Testcontainer leaked reference data); separating RED from GREEN exposed a naive-UTC session-zone test bug; review found the reference-key classpath path issue. Continue: run the whole integration suite before calling a task/branch done; pin the naive-UTC timestamp contract. Stop: editing a generated `*ResourceIT` to pass (fix reverted into own tests).
- Related lesson state: `run-the-whole-integration-suite` is a candidate standing lesson (sources 2026-12-14, Plan 12); `fix-generated-test-failures-outside-generated-files` materialized 2026-12-14; `place-a-rule-where-its-topic-lives` remains deferred with a 2026-12-13 Plan 11 source.
- **No retrospective entry yet for Plan 3a Consumer browse or the 2026-12-19 role-aware landing** — the newest entry in `retrospectives.md` is Plan 12 (2026-12-14).

## How to find more

- Docs: `docs/superpowers/specs/2026-12-12-mfg-design.md`, `docs/superpowers/specs/2026-12-13-mfg-seed-contract.md`, `docs/superpowers/plans/2026-12-13-mfg-foundation.md`, `docs/superpowers/plans/2026-12-14-mfg-offer-pipeline.md`, `docs/superpowers/plans/2026-12-18-mfg-consumer-core.md`, `docs/superpowers/plans/2026-12-19-mfg-role-landing.md`, `docs/superpowers/specs/2026-12-19-mfg-role-landing-design.md`, `docs/superpowers/retrospectives.md`, `mfg/AGENTS.md`.
- History: `git log --date=short --oneline -- docs/superpowers mfg`, `git log --follow -- <path>`, `git show <hash> --stat`, `git diff -- docs/superpowers/specs/2026-12-12-mfg-design.md` (to see the uncommitted 3a.5 backlog).
- Conversations: `opencode session list`, then `opencode session export <id> --sanitize`.
