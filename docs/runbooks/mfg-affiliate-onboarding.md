# MFG affiliate onboarding and verified-terms runbook

Date: 2027-01-02
Status: Owner action pending — affiliate terms are **not** verified yet
Issue: [#149](https://github.com/malikhan5049/myportfoliov2/issues/149)
Scope: v1 — direct partner affiliate links behind configuration (`amazon.sa` Associates and noon)
Related: [MFG design spec](../superpowers/specs/2026-12-12-mfg-design.md) (D7, D13, D15, Owner TODOs), [MFG AGENTS.md](../../mfg/AGENTS.md), [Release and rollback runbook](release.md)

Purpose: hand the owner a checklist to obtain, verify and enable affiliate programmes for MFG v1 without any coding agent creating accounts, entering credentials or committing real tracking tags. The v1 feature ships behind configuration and stays inert until the owner sets verified values. **Nothing in this runbook asserts that a programme term is verified.** Every unconfirmed cell stays `TO VERIFY — owner action` until the owner checks the official programme page.

## Decisions already made

- **Launch direct partners first:** Amazon.sa Associates and noon. These are the only programmes in v1 scope.
- **Affiliate networks deferred (TODO):** ArabClicks and Admitad are a later evaluation, not part of v1 onboarding. Direct partners must be live before networks are considered.
- **No agent registrations:** coding agents never sign up, register, create accounts or enter credentials/tags for any affiliate programme. Account creation, identity/tax/payout details and acceptance of programme terms are owner actions.
- **Feature behind config:** v1 is built, tested and merged behind configuration flags; it does not require these decisions before implementation.

### Open decisions (do not block implementation)

These must be confirmed by the owner before launch (enabling `MFG_AFFILIATE_ENABLED` in production):

1. **Individual vs company** entity for registrations, tax and payouts.
2. **Which categories** to launch first (e.g. shopping vs grocery vs dining; decide from programme coverage and approved content).
3. **Saudi advertising licence (Mawthooq):** confirm with an adviser whether affiliate/outbound marketing needs a Mawthooq advertising licence and how it applies. Record the advice and outcome before launch.

## How v1 is built behind configuration

The v1 implementation is delivered under issue #149; the contract below is what the runbook and owner steps configure.

### Offer affiliate metadata fields

Affiliate data lives on the offer (and, where the importer supports it, in optional CSV affiliate columns) rather than in a separate network feed:

| Field                | Meaning                                                                                             |
| -------------------- | --------------------------------------------------------------------------------------------------- |
| Merchant             | Merchant/brand the offer belongs to (existing `Merchant` relationship)                              |
| Program              | Affiliate programme id matched to config (`amazon-sa`/`amazon-associates`, `noon`/`noon-affiliate`) |
| Destination URL      | The raw merchant destination URL                                                                    |
| Coupon code          | Optional coupon/promotion code to surface with the offer                                            |
| Commission type/rate | Commission model and rate recorded from the programme terms                                         |
| Cookie window (days) | Attribution/cookie window recorded from the programme terms                                         |
| Disclosure flag      | Whether the offer must carry the affiliate-link disclosure marker                                   |
| Last verified date   | `affiliate_last_verified_at` — when the owner last checked the terms/offer                          |

No offer is servable without `sourceUrl` and `lastVerifiedAt` (D7). Affiliate offers keep `sourceTier = AFFILIATE`; re-verification updates `affiliate_last_verified_at` and the checklist below.

### Environment and configuration

All tracking is environment/config only. Everything defaults to **disabled/empty**; with config off, tracked URL rewriting is disabled and the outbound route falls back to the raw destination (click logging and the offer's disclosure flag still operate).

| Variable                           | Purpose                                                                  | Value guidance                                                                                       |
| ---------------------------------- | ------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------- |
| `MFG_AFFILIATE_ENABLED`            | Master switch for affiliate behaviour                                    | `false` until the owner has verified terms; `true` only at launch                                    |
| `MFG_AFFILIATE_CLICK_SALT`         | Secret salt for anonymised click/session hashing                         | Owner-generated random secret; deployment environment only — never committed or pasted in issue/docs |
| `MFG_AFFILIATE_AMAZON_SA_ENABLED`  | Per-programme switch for Amazon.sa Associates                            | `false` until verified; `true` by owner                                                              |
| `MFG_AFFILIATE_AMAZON_SA_TAG`      | Amazon.sa Associates tracking tag                                        | Placeholder only in examples; real tag set in deployment environment, never committed                |
| `MFG_AFFILIATE_AMAZON_SA_TEMPLATE` | Tracked URL format/template (how the tag is inserted into a destination) | Recorded from official programme page; placeholder in examples                                       |
| `MFG_AFFILIATE_NOON_ENABLED`       | Per-programme switch for noon                                            | `false` until verified; `true` by owner                                                              |
| `MFG_AFFILIATE_NOON_TAG`           | noon tracking tag / affiliate id                                         | Placeholder only in examples; real value set in deployment environment, never committed              |
| `MFG_AFFILIATE_NOON_TEMPLATE`      | Tracked URL format/template for noon                                     | Recorded from official programme page; placeholder in examples                                       |

Rules:

- **Never commit real tags, salts or credentials** in code, config, tests, issues, PRs or this document. Use placeholder values in examples (e.g. `example-tag-20`); tests use placeholder tags only.
- Keep `MFG_AFFILIATE_ENABLED` off (and per-programme flags off) until the checklist row for that programme is verified and signed off by the owner.
- Configuration values shown in deployment docs are `<set-by-owner>` placeholders, not real identifiers.

### Public outbound redirect

`GET /api/public/offers/{id}/out`

- Validates the destination is an `http` or `https` URL; invalid schemes are rejected (no arbitrary redirects).
- When affiliate config is enabled for the offer's programme, rewrites to the tracked destination using the programme template/tag and returns `302` to the tracked URL.
- When config is disabled (or no affiliate data is present), returns `302` to the raw destination URL.
- Logs an **anonymised** click row in the `affiliate_click` table: offer, merchant, program, session hash (derived with `MFG_AFFILIATE_CLICK_SALT`, no raw personal identifier), timestamp.
- A click row is attribution telemetry only — it is **not** conversion evidence and must never be used to claim verified savings (D13/anti-goal).

### Disclosure, ranking and dedupe

- **Disclosure in browse UI:** offers carrying the disclosure flag (or `sourceTier = AFFILIATE` / monetized deep link) display an explicit "affiliate link" marker. Copy uses i18n keys in both `en` and `ar-ly`; no hardcoded strings.
- **Ranking guard test:** a test proves commission/affiliate metadata does not affect offer ranking (ranking stays fit-score driven).
- **Duplicate preference:** when an affiliate offer and an existing offer describe an identical deal, the affiliate offer is preferred for the duplicate so the user routes through the tracked link — without changing the deal price or ranking.

## Verified-terms checklist

Fill every cell from the official programme page/agreement. Leave `TO VERIFY — owner action` until confirmed; do not guess official URLs, rates or windows. Record the official terms URL once the owner finds it.

| Program/network      | Merchant  | Eligibility (individual vs company; KSA) | Website/app approval     | Commission type/rate     | Cookie window            | Payout method/minimum/timing | Coupon-code support      | Tracked URL/tag format   | Disclosure requirements  | Official terms URL                                              | Verified by/date         | Status                            |
| -------------------- | --------- | ---------------------------------------- | ------------------------ | ------------------------ | ------------------------ | ---------------------------- | ------------------------ | ------------------------ | ------------------------ | --------------------------------------------------------------- | ------------------------ | --------------------------------- |
| Amazon.sa Associates | Amazon.sa | TO VERIFY — owner action                 | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action     | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action (official programme page — record URL) | TO VERIFY — owner action | Unverified — owner action pending |
| noon                 | noon      | TO VERIFY — owner action                 | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action     | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action | TO VERIFY — owner action (official programme page — record URL) | TO VERIFY — owner action | Unverified — owner action pending |

Notes for the owner:

- A programme row may be enabled only when all eligibility/terms cells are verified and the official terms URL is recorded.
- If a programme does not support KSA individuals or the site/app does not pass approval, record that outcome in Status and keep that programme disabled.

## Owner sign-up steps

1. **Decide entity:** choose individual vs company, and the tax/payout details used for registrations. This is an owner action; agents do not create accounts.
2. **Decide launch categories:** pick the offer categories to launch first for affiliate coverage.
3. **Confirm licensing:** confirm the Saudi advertising/Mawthooq licence requirement with an adviser and record the outcome with the open decisions.
4. **Apply on each official programme page:** Amazon.sa Associates and noon. Record the official terms URL in the checklist. Do not paste credentials into code, the issue or this file.
5. **Complete site/traffic verification:** satisfy each programme's website/app approval and traffic requirements.
6. **Obtain tag/link format:** record the tracking tag/id, URL format/template, cookie window and commission terms in the checklist.
7. **Configure environment only:** set `MFG_AFFILIATE_CLICK_SALT` and the per-programme `*_ENABLED`, `*_TAG`, `*_TEMPLATE` values in the deployment environment (never commit them). Leave the master `MFG_AFFILIATE_ENABLED` off until the checklist is complete.
8. **Configure offers / CSV optional affiliate columns (optional):** attach affiliate metadata and/or populate the optional CSV columns (`affiliate_merchant`, `affiliate_program`, `affiliate_destination_url`, `affiliate_coupon_code`, `affiliate_commission_type`, `affiliate_commission_rate`, `affiliate_cookie_window_days`, `affiliate_disclosure`, `affiliate_last_verified_at`) for approved offers, marking `source_tier = AFFILIATE` and `affiliate_last_verified_at` as appropriate.
9. **Verify disclosure and terms:** check the browse UI (both `en` and `ar-ly`) shows the disclosure marker and offers/coupons are consistent with programme terms and partner pricing.
10. **Record verification:** set `affiliate_last_verified_at`, fill the checklist row, and update Status from pending.
11. **Enable and smoke-test live click path:** set `MFG_AFFILIATE_ENABLED=true` for approved programmes, click an offer's outbound link, confirm `302` to the tracked destination and a new anonymised row in `affiliate_click`.
12. **Monitor programme dashboards:** watch clicks/conversions/commissions per programme; re-verify terms periodically and update the checklist and `affiliate_last_verified_at`.
13. **Later evaluate networks (TODO):** after direct partners are live and stable, evaluate ArabClicks/Admitad as a follow-up — not part of v1 onboarding.

## Compliance notes

- **Disclosure is mandatory** for affiliate offers and monetized deep links (design D13): the UI shows the "affiliate link" marker in `en` and `ar-ly`.
- **No misleading prices:** show only prices/discounts backed by `sourceUrl` and `lastVerifiedAt`; never invent or stale-display affiliate offers, coupons or price history.
- **Freshness and last-verified:** re-verify offers and programme terms; `affiliate_last_verified_at` and the checklist date are the audit trail. Affiliate feed rows stay `AFFILIATE` provenance and do not overwrite/withdraw other tiers.
- **Programme terms and Saudi advertising rules:** follow each programme's terms (disclosure wording, coupon rules, link usage, trademark rules) and the Saudi advertising framework. The Mawthooq advertising licence question remains open and must be confirmed before launch.
- **No secrets, no agent sign-ups:** agents never register accounts or handle credentials/tags. Never commit real tags, salts, credentials or payout details; keep them in the deployment environment only.

## Intentionally out of v1

- Affiliate network accounts, postback/feed integrations and automated feed ingestion (ArabClicks/Admitad) — deferred TODO after direct partners are live.
- Automated conversion/payout import and a revenue-reporting UI — follow-up work, not v1.
- Real credentials/tags committed anywhere — credentials are deployment-environment only.
- Automated click-to-savings claims — clicks are anonymised telemetry and never proof of a purchase; verified savings stay with the affiliate postback path (D15).
