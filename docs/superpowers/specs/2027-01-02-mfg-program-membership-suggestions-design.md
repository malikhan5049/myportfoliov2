# MFG Program, Card and Membership Suggestions Design

- **Date:** 2027-01-02
- **Status:** Draft — for owner review (spec-only; no implementation)
- **Issue:** [#106 — program/services/membership suggestions](https://github.com/malikhan5049/myportfoliov2/issues/106)
- **Scope:** `mfg` only for v1; design/specification only in this change
- **Related designs:** [`2026-12-12-mfg-design.md`](2026-12-12-mfg-design.md) (D3, D13, D14, D22), [`2026-12-29-mfg-offer-matching-taxonomy-browse-design.md`](2026-12-29-mfg-offer-matching-taxonomy-browse-design.md), [`2027-01-01-mfg-offer-serving-phase1-design.md`](2027-01-01-mfg-offer-serving-phase1-design.md), [`2026-12-25-mfg-calendar-timing-design.md`](2026-12-25-mfg-calendar-timing-design.md)
- **Related ADRs:** [`ADR-0004`](../../adr/0004-mfg-calendar-first-timing-engine.md) (honest, sourced answers), [`ADR-0005`](../../adr/0005-mfg-calendar-planned-occasions.md) (no new entity where existing model suffices) — this design proposes a new ADR-0006 before implementation if the recommended approach is accepted.
- **Risk flags:** `auth/identity`, `database migration` (medium/large slices), `module federation/UI` (mfg federation remote)
- **Size classification:** large

## 1. Intent and problem

Issue #106 asks for a system that "will suggest best card, account, membership to buy based on purchase history".

Today MFG is a catalogue and planning companion, not a purchase-history product:

- It knows **card products** (`CardProduct`: issuer, name, network, type, tier, imageUrl), **membership programmes** (`MembershipProgramme`: name, price, renewalPeriod, affiliateUrl), and which cards the user says they hold (`UserCard`), per `mfg/mfg.jdl:89-101,163-168`.
- It knows **eligibility requirements** on offers (`EligibilityRule` kind `CARD` / `PROGRAMME`, optional `cardProduct` or `programme`, and D22 scope fields `cardIssuer`, `cardNetwork`, `cardType`), per `mfg/mfg.jdl:157-161,227-241` and `docs/superpowers/specs/2026-12-12-mfg-design.md` D22.
- It knows **user-entered planning signals** (`PreferenceSignal`, `Commitment`, `CommitmentItem`, `SavingsEvent`, `BudgetEnvelope`), per `mfg/mfg.jdl:170-217`.
- It does **not** have purchase history: `orders` owns `Order` (`orderNumber`, `orderDate`, `totalAmount`, `status`) and `payments` owns `Payment` (`reference`, `amount`, `currency`, `status`, `createdAt`) and `Invoice`; neither has a `userKey`, merchant, category or line items. `gateway`'s `AppCard` is the app-catalogue card, not a payment card (`gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java`).
- There is no suggestion/recommendation entity, endpoint or UI in `mfg`; `service.me` currently contains only `MeProfileService`, and the only `service` classes related to ranking/eligibility are the offer search, matching and insights services.

Two existing constraints bound the answer:

1. **The regulated surface (D3 non-goal 7).** `docs/superpowers/specs/2026-12-12-mfg-design.md:80` says "Investment, card and loan recommendations — the regulated surface. Even long term it stays 'compare and educate'." A literal "best card to buy" ranking would contradict an accepted design decision unless the owner deliberately supersedes it.
2. **No card secrets and no fabricated financial claims.** D13 (`2026-12-12-mfg-design.md:318-326`) forbids unsupported "You saved X" claims, and `mfg/AGENTS.md` forbids card numbers, expiry or CVV anywhere. D7 applies PDPL minimum-collection, purpose-limitation, deletion-on-request and explicit consent.

The problem to solve is therefore narrower and more useful than a generic recommender: **help a signed-in user compare cards and membership programmes against their own declared spending and MFG activity, using deterministic arithmetic, explicit assumptions and no regulated advice.**

## 2. Goals

- **G1 — Explainable fit, not an opaque verdict.** For a signed-in user, show which cards or membership programmes are likely to pay off given their declared monthly spending by category and/or MFG-confirmed activity, with the inputs, assumptions, estimated cost/benefit range and confidence visible.
- **G2 — Honest cold start.** Users with no history still get value from a non-personalised "compare and educate" baseline; an empty state tells them exactly what would unlock a personalised view.
- **G3 — Privacy by construction.** No bank credentials, no open banking, no card numbers/CVV/expiry, no raw receipt or transaction import; spend inputs are user-declared or derived from the user's own MFG records with explicit consent and deletion support.
- **G4 — Commercial neutrality.** Affiliate links or commission never influence ordering, scoring or inclusion. Any affiliate link carries the existing explicit affiliate marker (D13).
- **G5 — Low cost and small blast radius.** Compute deterministically in `mfg` from existing catalogue and user tables; no LLM, no paid third-party data, no new infrastructure or schedule, no cross-service calls in v1.
- **G6 — Bilingual and accessible.** Every string has `en` and `ar-ly` translation keys; RTL, keyboard, focus and reduced-motion behaviour are part of acceptance.

## 3. Non-goals and anti-goals

### Non-goals (v1)

- **Regulated financial advice or "best product" verdicts.** No "you should get card X", no approval odds, credit scoring, rewards maximisation promises, loan/investment/account products.
- **Bank account aggregation, open banking or real card detection.** Already dropped permanently (`2026-12-12-mfg-design.md:78`).
- **Receipt OCR or transaction scraping.** Non-goal 9 (`2026-12-12-mfg-design.md:82`).
- **Cross-service purchase history from `orders` / `payments`.** Those entities lack user linkage and line items; importing them is a separate owner-gated contract, consent and ADR decision (see section 6, Option B).
- **A new paid data source, LLM or recommender model.** No external API calls in v1.
- **Applying the generated entity screens to consumer users.** Generated CRUD remains `ROLE_ADMIN` only (D14; `2026-12-12-mfg-design.md:328-334`).
- **Changing `reactive-mf.jdl` or re-generating apps.** Any new entity is added only with `npx jhipster entity <Name>` inside `mfg/` and a forward-only Liquibase changelog registered in `master.xml`.
- **Auto-applying or auto-enrolling** a card or membership; the user leaves MFG through an explicit link (with affiliate marker where applicable).

### Anti-goals

- Presenting a computed estimate as a guarantee, or saying "you saved X" without ledger evidence (D13).
- Hiding cost, renewal period or missing data to make a suggestion look better.
- Ranking an affiliate programme above a non-affiliate one.
- Storing free-text notes, transaction descriptions or purchase line items.
- Adding a new schedule, direct insert path or bypass of the offer lifecycle rules from `mfg/AGENTS.md`.

## 4. Verified baseline and constraints

| Fact                                                                                                                                                                                               | Evidence                                                                                                                                     |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `CardProduct` has issuer, name, network, type, tier, imageUrl only; **no annual fee, rewards rate or benefits**                                                                                    | `mfg/mfg.jdl:89-96`                                                                                                                          |
| `MembershipProgramme` has name, price, renewalPeriod (String), affiliateUrl                                                                                                                        | `mfg/mfg.jdl:163-168`                                                                                                                        |
| `UserCard` links a user to a held `CardProduct`; there is no user-held programme entity                                                                                                            | `mfg/mfg.jdl:98-101,227-228`                                                                                                                 |
| `EligibilityRule` supports card/programme eligibility and D22 card scope fields                                                                                                                    | `mfg/mfg.jdl:157-161`; `2026-12-12-mfg-design.md` D22                                                                                        |
| `PreferenceSignal` stores category/attribute weights per userKey; `SavingsEvent`/`Commitment` store MFG activity, not purchase amounts                                                             | `mfg/mfg.jdl:170-217`                                                                                                                        |
| `Order` and `Payment` have no `userKey`, merchant, category or line items                                                                                                                          | `orders/src/main/java/com/okta/developer/orders/domain/Order.java`; `payments/src/main/java/com/okta/developer/payments/domain/Payment.java` |
| `AppCard` is the app-catalogue card, not a payment card                                                                                                                                            | `gateway/src/main/java/com/okta/developer/gateway/domain/AppCard.java`; `2026-11-29-gateway-service-catalog-design.md`                       |
| Personalisation package is `service.me`; only `MeProfileService` exists; no suggestion classes or UI                                                                                               | `mfg/src/main/java/com/okta/developer/mfg/service/me/`; `mfg/AGENTS.md`; webapp grep                                                         |
| Generated REST resources are `ROLE_ADMIN` only; bespoke consumer endpoints live under `/api/me/**` and `/api/public/**`                                                                            | `2026-12-12-mfg-design.md` D14; `mfg/AGENTS.md`                                                                                              |
| No card numbers, expiry or CVV; no fabricated savings claims; affiliate links are marked                                                                                                           | `mfg/AGENTS.md`; `2026-12-12-mfg-design.md` D13                                                                                              |
| PDPL minimum collection, purpose limitation, deletion on request, explicit consent for location; deletion procedure D7                                                                             | `2026-12-12-mfg-design.md:108` (constraints), D7                                                                                             |
| `mfg` is a module-federation remote; shared imports must stay relative to the Vite root; i18n locales are `en` and `ar-ly`                                                                         | root `AGENTS.md`; `mfg/AGENTS.md`                                                                                                            |
| Approval matrix: drafts and code/tests are autonomous; Issue edits and `ready-for-agents` are owner-only; auth/security/privacy-sensitive changes escalate; DB migration apply is Approve-then-act | `docs/agentic-sdlc/approval-matrix.md`                                                                                                       |

### Design-review threshold

This is a **risk-flagged** change (identity, personal financial profile, possible new entities/migrations, UI). Per `docs/agentic-sdlc/design-review-checklist.md`, a dated spec is required (this document) and an ADR is required before implementation for the "compare-and-educate suggestions, local-only evidence, no regulated advice" decision. The owner must record approval in the Issue/PR trace. This spec-only PR is a draft and does not self-approve.

## 5. Options considered

| Option                                                            | Description                                                                                                                                                                                                        | Pros                                                                                                                                                           | Cons / risks                                                                                                                                                                                                                        | Verdict                                                              |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| **A. Local MFG evidence + declared spend profile (recommended)**  | Compute suggestions in `mfg` from existing catalogue/eligibility data, `UserCard`, `PreferenceSignal`, MFG activity, plus an opt-in declared monthly spend-by-category profile. No cross-service or external data. | Smallest privacy surface; PDPL-friendly; deterministic and explainable; no new infrastructure; works offline from paid APIs; honours D3 "compare and educate". | Less precise than real transaction history; requires user input for cold start; cards lack fee/benefit metadata so card suggestions can only show eligibility coverage unless the owner approves extra card metadata.               | **Recommended for v1.**                                              |
| **B. Cross-service purchase history (`orders`/`payments`)**       | Add user linkage and line-items/merchant categories to orders/payments; mfg calls or consumes events to derive category spend.                                                                                     | Uses real purchase history from the issue wording; better personalisation.                                                                                     | Requires schema/contract changes in two other services; currently no user or item data; expands PII/PDPL scope, auth and deletion propagation; cross-service failure modes; needs separate ADR, owner approval and security review. | Defer; owner-gated separate issue/ADR only if A proves insufficient. |
| **C. Bank/open-banking/receipt OCR or credit bureau data**        | Import real transactions or credit data.                                                                                                                                                                           | Highest accuracy.                                                                                                                                              | Explicitly non-goal/permanently dropped (open banking), OCR non-goal; regulated/security/commercial cost; card-data boundary.                                                                                                       | Rejected.                                                            |
| **D. Editorial "best membership" list or public calculator only** | Static ranking/calculator with no personal data.                                                                                                                                                                   | Trivial to build; no privacy risk.                                                                                                                             | Not based on purchase history; easy to become an unsubstantiated "best" claim or affiliate placement; low user value.                                                                                                               | Only as the anonymous baseline inside A, never as the whole feature. |

### Why not use an LLM or scoring model

An LLM would add cost, non-determinism, potential leakage of personal financial context and hard-to-test claims. The decision surface is small and arithmetic: category spend × eligible offer/catalogue evidence − programme cost. Deterministic rules are cheaper, testable and easier to explain, consistent with D9 (computed answers, not generated).

## 6. Recommended approach

### 6.1 Product framing: "compare and educate"

The feature is labelled in UI copy as a comparison based on the user's inputs, not a recommendation to buy. For **membership programmes**, MFG can show:

- annualised programme cost (from `price` and `renewalPeriod`, once the period format is confirmed),
- which active/eligible offers and categories the programme unlocks (eligibility `PROGRAMME` / `programme` link),
- an estimated annual benefit **range** derived from the user's declared monthly spend in unlocked categories, and how many eligible offers exist in the current catalogue,
- assumptions, confidence and missing-data prompts.

For **cards**, `CardProduct` currently has no annual fee, rewards or benefits fields. Therefore v1 shows a card only as **eligibility coverage** ("this card unlocks N active offers in your categories that you cannot currently use with your declared cards") and explicitly says fee/benefit data is not available. Suggesting a card "to buy" without fee/benefit data would violate D13's evidence rule; adding fee/benefit metadata is a separate owner decision (Open Question 3).

### 6.2 Evidence sources (v1)

| Evidence               | Source                                                           | Use                                                                                                  | Consent / privacy note                                           |
| ---------------------- | ---------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| Held cards             | `UserCard`                                                       | Exclude already-held cards; show which offers are blocked by missing cards                           | Existing authenticated user data                                 |
| Category interests     | `PreferenceSignal`                                               | Weight categories when no declared spend exists (cold-start hint)                                    | Existing user-scoped data                                        |
| MFG activity           | `Commitment`, `CommitmentItem`, `SavingsEvent`                   | Large slice: category usage hints from user-confirmed/resolved items; no raw amounts exposed to logs | User's own MFG records; delete with account (D7)                 |
| Declared spend profile | New `SpendProfile` entity (medium slice)                         | Monthly amount per `OfferCategory` entered by the user                                               | Explicit consent + easy edit/delete; no transaction descriptions |
| Catalogue eligibility  | `Offer`, `EligibilityRule`, `CardProduct`, `MembershipProgramme` | Count active servable offers and unlocked categories; programme cost                                 | Public catalogue data                                            |
| Feedback               | New `SuggestionFeedback` entity (large slice)                    | Useful / not useful / already have; hides dismissed items and records already-held programmes        | User-scoped; no free text                                        |

Explicitly not used: `Order`, `Payment`, `Invoice` (no user linkage), bank data, location, raw search logs, or any data from another user. The user's location is not needed for recommendations.

### 6.3 Ranking and scoring rules

- **Hard filters:** exclude `CardProduct` already present in the user's `UserCard`; exclude `MembershipProgramme` flagged `ALREADY_HAVE`; exclude inactive/withdrawn/expired offers using the existing serving contract; never surface a suggestion with no eligible catalogue evidence unless it is a plain programme comparison with all inputs shown.
- **Deterministic fit explanation:** compute per candidate:
  - `unlockedCategories`: categories with active offers whose eligibility rules require the candidate and are not satisfied by the user's declared holdings;
  - `eligibleOfferCount`: count of active servable offers unlocked (capped display, not a promise of availability);
  - for programmes: `annualCost` from `price` and parsed `renewalPeriod`, and `estimatedBenefitRange` from declared spend × a documented conservative benefit assumption range supplied by the catalogue/editorial configuration — never invented per user;
  - `fitReasonCodes`: stable codes (e.g. `UNLOCKS_YOUR_TOP_CATEGORY`, `COST_ABOVE_DECLARED_SPEND`, `NO_DECLARED_SPEND`, `INSUFFICIENT_CARD_METADATA`) returned as codes and localized client-side, matching the ADR-0004 pattern.
- **No opaque score:** order by explicit deterministic tuple (e.g. number of matched declared categories, then confidence, then lower annual cost, then stable name/id). If a numeric "fit" value is shown, it must be a documented calculation with visible inputs and a range; `affiliateUrl` must be excluded from every sort and filter (test-enforced).
- **D13 guards:** no "you saved", no "best", no guaranteed savings; wording is "estimated", "based on your inputs", "not financial advice"; no countdown/urgency patterns.

### 6.4 Data model sketch

**No schema change in the small slice.** Existing entities are read through repositories.

Medium slice — `SpendProfile` (generated with `npx jhipster entity SpendProfile` inside `mfg/`, never by editing `mfg.jdl` or `reactive-mf.jdl`):

| Field            | Type                     | Notes                                                                                               |
| ---------------- | ------------------------ | --------------------------------------------------------------------------------------------------- |
| `userKey`        | `String` required        | Keycloak subject or existing anon key; server-derived from the token, never taken from request body |
| `category`       | `OfferCategory` required | Reuses existing enum                                                                                |
| `monthlyAmount`  | `BigDecimal` required    | Minor-unit handling/validation (≥ 0, upper bound); currency SAR default                             |
| `currency`       | `String` required        | ISO-4217, default `SAR`                                                                             |
| `consentGivenAt` | `Instant` required       | Evidence of explicit consent for this purpose                                                       |
| `createdAt`      | `Instant` required       | Audit                                                                                               |
| `updatedAt`      | `Instant`                | Last edit                                                                                           |

Unique user/category constraint and deletion by `userKey` are enforced in repository/service and a Liquibase changeset registered in `master.xml`. Generated CRUD screen/routes stay `ROLE_ADMIN` only (D14/ArchUnit/security contract tests). If the generator's default entity screen is not needed, it still remains admin-only rather than consumer-facing.

Large slice — `SuggestionFeedback` (again via entity sub-generator): `userKey`, `subjectKind` (`CARD` \| `PROGRAMME`), `subjectKey`, `verdict` (`USEFUL` \| `NOT_USEFUL` \| `ALREADY_HAVE`), `createdAt`, with a unique `(userKey, subjectKind, subjectKey)` constraint. Optional `UserProgramme` (`userKey`, `programme` → `MembershipProgramme`) is only added if the owner wants structured held-programme tracking instead of `ALREADY_HAVE` feedback (Open Question 5).

No card secrets/PAN/CVV/expiry columns anywhere. No free-text columns are added to either entity.

### 6.5 API sketch

All consumer endpoints are bespoke `mfg` controllers, user-scoped, and derive `userKey` from the authenticated token (never from a path/body parameter). Errors follow existing 401/403/404/400 semantics.

**`GET /api/me/suggestions?kind=CARD|PROGRAMME|ALL`** (authenticated)

```json
{
  "generatedAt": "2027-01-02T10:00:00Z",
  "basis": "DECLARED_PROFILE",
  "disclosureKey": "mfgSuggestions.disclosure.compareEducate",
  "items": [
    {
      "kind": "PROGRAMME",
      "subjectKey": "membership-programme:12",
      "nameEn": "Example Programme",
      "nameAr": "برنامج تجريبي",
      "annualCost": 199.0,
      "currency": "SAR",
      "eligibleOfferCount": 14,
      "matchedCategories": ["DINING", "SHOPPING"],
      "estimatedBenefitRange": { "low": 120.0, "high": 260.0, "currency": "SAR" },
      "confidence": "MEDIUM",
      "reasonCodes": ["UNLOCKS_YOUR_TOP_CATEGORY", "ESTIMATE_BASED_ON_DECLARED_SPEND"],
      "assumptionsKeys": ["mfgSuggestions.assumption.savingsRange"],
      "alreadyHeld": false,
      "externalUrl": null,
      "affiliateDisclosure": false
    }
  ],
  "emptyReasonCode": null
}
```

- `basis` is `DECLARED_PROFILE`, `MFG_ACTIVITY`, `SAVINGS_HISTORY` (large slice) or `NONE`.
- When `NONE`, `items` is empty with `emptyReasonCode = NO_DECLARED_PROFILE` and the client shows an invitation to add categories or use the public comparison.
- `reasonCodes`/`assumptionsKeys` are localization keys; backend returns no user-facing prose. `estimatedBenefitRange` is omitted (not zero-filled) when data is insufficient.
- `externalUrl` is only rendered with the affiliate marker when `affiliateDisclosure` is true (D13). No automatic redirect.
- `kind=ALL` is a union sorted by deterministic rules; no cross-user or shared cache key may store responses.

**Medium slice profile endpoints** (authenticated):

- `PUT /api/me/spend-profile` — replace the user's declared categories/amounts with consent timestamp; validates category enum, amount bounds, currency; idempotent per user; returns the saved profile.
- `GET /api/me/spend-profile` — own profile only.
- `DELETE /api/me/spend-profile` — deletes all own profile rows; participates in the D7 account-deletion path; suggestions revert to `NONE`/activity basis.

**Large slice feedback endpoint** (authenticated): `POST /api/me/suggestion-feedback` with `{ subjectKind, subjectKey, verdict }`; rejects unknown subject or invalid verdict with 400, upserts own row. No free text.

**Anonymous baseline (small slice):** public read-only comparison of `CardProduct` and `MembershipProgramme` catalogue facts with eligibility counts, no personal inputs and no persistence, exposed under the existing public allowlist pattern (or rendered from existing public card/offer endpoints if no new endpoint is needed). The public allowlist contract test in `mfg` must be updated with negative tests for any new public route.

### 6.6 Auth and security

- `/api/me/**` requires an authenticated bearer token; the `userKey` is derived exactly as existing `/api/me/**` endpoints do. Anonymous calls to `/api/me/**` return 401.
- Ownership checks on every read/write; no client-supplied `userKey`; repository queries always filter by the authenticated user.
- New generated entity resources are admin-only via the existing D14 enforcement; add path coverage to the generated-resource contract test.
- Validate all inputs (category enum, decimal scale/range, currency length, enum verdicts, bounded pagination); reject unknown fields; never log tokens, spend amounts, userKey or suggestion responses. Metrics are aggregate counters only (e.g. `mfg.suggestions.requests{kind, basis}`).
- Untrusted-input rule: any text coming from the catalogue (names, URLs) is rendered as text/validated; external links use an allowlist (http/https) and are clearly external.

### 6.7 Privacy and PDPL

- **Minimum collection:** only category + monthly amount + consent timestamp; no transaction descriptions, merchant names, receipts, account numbers or card secrets.
- **Purpose limitation:** used only to compute this user's suggestions; not used for ads, not shared with partners, not sent to third parties/LLMs.
- **Consent:** explicit, versioned consent recorded (`consentGivenAt`, plus consent text/version); withdraw by deleting the profile; suggestions degrade gracefully.
- **Deletion:** `DELETE /api/me/spend-profile` and the D7 account-deletion flow remove all profile/feedback rows; cached per-user responses (if any) are keyed with short TTL and invalidated on write, or avoided in v1.
- **Access/transparency:** user can view and edit every input used; "why this suggestion?" shows inputs and assumptions.
- **Retention:** keep while the user has an account/profile; no separate long-lived analytics copy.
- **No card data, ever:** never collect PAN/CVV/expiry; `affiliateUrl` is catalogue metadata, not payment details.

### 6.8 Cost and performance

- Compute on read from small per-user tables plus catalogue aggregates; bounded queries and response item cap (e.g. top 5 per kind); cache catalogue eligibility counts via existing catalogue data/insights, not per-user global caches.
- No external API calls, no LLM, no new scheduler or message broker; reuses `mfg` Postgres/PostGIS and existing caches.
- Meter only if desired through existing `UsageEvent` (`feature = "suggestions"`, `costUnits = 1`) consistent with existing metering; no spend.
- Per-user request latency target is comparable to existing `/api/me/**` reads; no N+1 over offers/categories (aggregate counts in repository SQL).

### 6.9 UI direction (advisory; unattended assumption — owner to confirm)

MFG is a bilingual household-money companion, not a brokerage dashboard. The suggestions screen should read like a **comparison ledger**: one quiet sheet of rows with visible arithmetic and missing-data honesty, not a grid of promo cards or a "top pick" hero.

- **Palette tokens:** `--mfg-ink #12211D` (text/headers), `--mfg-paper #F3F5F0` (surface), `--mfg-teal #0F6B5C` (primary action/positive evidence), `--mfg-ochre #A56A1A` (cost/attention, used sparingly), `--mfg-line #C9D1CA` (dividers), plus dark-mode equivalents via existing theme tokens. Avoid urgency red/green "deal" gradients.
- **Typography:** one bilingual family, `IBM Plex Sans Arabic` (or the app's existing Latin/Arabic stack if it already covers both), weights 400/500/600, tabular numerals for money; no separate all-caps eyebrow labels.
- **Layout concept:** left-aligned (logical start) ledger table/list per candidate: name and kind → "why it fits" reason codes → cost/benefit range with assumptions link → coverage count → action. A short "what this is / is not" note sits at the top of the sheet. Progressively disclose assumptions inline; on narrow screens rows stack into labelled definition lists. Wireframe note:

```text
[ Suggestions ]                       Based on what you entered · Edit inputs
This compares cards and programmes using your inputs. Not financial advice.

Programme A                  Cost SAR 199/yr   Estimate SAR 120–260/yr   Medium confidence
  Unlocks 2 of your top categories · 14 offers in the catalogue
  Assumptions ▾               Compare details →

Card B                       Fee data not available
  Unlocks 8 offers in DINING you cannot use today
  You don't hold this card     View eligible offers →

(no declared spend) Add your monthly categories to see estimated fit →   or browse public comparison
```

- **Principles:** evidence first (inputs and arithmetic visible), no dark patterns/urgency, one accent for action, clear empty/loading/error states, RTL `ar-ly` mirrored with logical properties, WCAG AA contrast, visible focus, reduced-motion respected, 44 px touch targets. Validate the visual direction against the `frontend-design` critique lens before building.

## 7. Phased implementation plan

Each slice is shippable independently. New entities are created only through the entity sub-generator; migrations are forward-only and applied only with owner approval (Approve-then-act).

### Small slice (S1) — Read-only eligibility coverage, no schema change

**Scope**

- Backend: authenticated `GET /api/me/suggestions` returning card/programme candidates derived from existing `UserCard`, `PreferenceSignal`, active servable offers and `EligibilityRule` only; excludes held cards; no monetary estimates for cards; programme cost shown only if `price`/`renewalPeriod` can be parsed safely; deterministic ordering and reason codes; no persistence/cache of user data.
- Optional anonymous public comparison read from existing catalogue data (no new data collection).
- Frontend: suggestions panel/section in `mfg` with disclosure, empty state, assumptions text, external-link handling, full `en` + `ar-ly` keys in a new `mfgSuggestions.json` (and any shared namespace additions); no new gateway route; module-federation exposes unchanged.
- Tests: unit + resource security/ownership tests; contract tests for response codes; webapp component tests.

**Acceptance criteria (S1)**

1. Anonymous `GET /api/me/suggestions` returns 401; user A's request never includes user B's cards/signals (repository filter and test).
2. A user holding card X never sees card X suggested; a card with eligible active offers in a category where the user lacks a covering card appears with `eligibleOfferCount` and reason code.
3. No response includes card numbers, expiry, CVV or unlocalized prose; all reason codes resolve in both `en` and `ar-ly`.
4. `affiliateUrl`/`affiliateDisclosure` changes do not alter ordering (test with fixture variations).
5. Frontend renders loading, empty, error and populated states; keyboard/focus tests pass; `npm run webapp:test --workspace mfg` passes.
6. `npm run backend:unit:test --workspace mfg` passes; D14 admin-only generated resource test remains green; no new Liquibase changeset.

### Medium slice (M1) — Declared spend profile and explainable programme estimates

**Scope**

- Generate `SpendProfile` via `npx jhipster entity SpendProfile` inside `mfg`; add Liquibase changelog + `master.xml` entry; generated screen remains admin-only; repository/service ownership filtering.
- `GET/PUT/DELETE /api/me/spend-profile` with consent timestamp, validation and D7 deletion path integration.
- Extend `/api/me/suggestions` to use declared spend: annualised programme cost, estimated benefit range (only when inputs sufficient), assumptions/confidence, `basis=DECLARED_PROFILE`, empty state `NO_DECLARED_PROFILE`.
- Frontend: category/monthly-amount input form with explicit consent, edit/delete, explainability panel and mobile stacking; i18n additions in both locales.
- Add ADR-0006 (Proposed → owner Accepted) before implementation.

**Acceptance criteria (M1)**

1. `PUT /api/me/spend-profile` rejects negative/out-of-range amounts, unknown categories and invalid currency with 400; persists only own rows; `GET` returns only the caller's profile.
2. Suggestions with a full declared profile show programme annual cost derived from `price`/`renewalPeriod`, benefit range, confidence and assumptions; with missing profile inputs they omit the range and return `NO_DECLARED_PROFILE`/`NO_DECLARED_SPEND` as applicable.
3. `DELETE /api/me/spend-profile` removes rows and subsequent suggestions revert to the small-slice basis; account-deletion test proves no orphaned profile rows.
4. Affiliate status never changes order or inclusion; ordering is deterministic for fixed fixtures.
5. Generated entity endpoints remain admin-only (existing contract test extended if needed); Liquibase changelog is registered and `npm run backend:integration:test --workspace mfg` (Docker/Testcontainers) passes for the repository/migration/auth path.
6. All new UI strings exist in `en` and `ar-ly`; webapp Vitest suite passes; accessibility checks for the form and disclosures pass.

### Large slice (L1) — MFG activity signals, feedback loop, and gated purchase-history contract

**Scope**

- Generate `SuggestionFeedback` via entity sub-generator (and optionally `UserProgramme` if Open Question 5 says yes); Liquibase changelog + `master.xml`.
- `POST /api/me/suggestion-feedback`; hide `NOT_USEFUL`/`ALREADY_HAVE` from default list or mark accordingly.
- Derive category signals from the user's own MFG records (`Commitment`/`CommitmentItem`/`SavingsEvent`) with explicit consent/opt-in, bounded lookback and no log leakage; extend `basis` values and rationale.
- Optional `UsageEvent` metering for suggestions if owner wants cost visibility.
- **Not in L1 unless separately approved:** importing `Order`/`Payment` purchase history (requires ADR, schema/user-linkage contracts in other apps and security review — see Option B). If approved later, treat as a separate L2 issue with consent, retention and failure-mode design.
- Full end-to-end tests (Cypress) for sign-in → profile → suggestions → feedback; performance test for bounded query counts/latency.

**Acceptance criteria (L1)**

1. Feedback upsert is idempotent per `(userKey, subjectKind, subjectKey)`, rejects invalid verdicts/subjects with 400 and is user-scoped; `ALREADY_HAVE`/`NOT_USEFUL` affects only that user's list.
2. Activity-derived suggestions show `basis=MFG_ACTIVITY`/`SAVINGS_HISTORY`, list only aggregates/reason codes (no raw amounts or transaction descriptions), and stop contributing after profile deletion/opt-out.
3. Logs, metrics and error payloads contain no spend amounts, userKey, tokens or suggestion bodies (tested via log capture/metrics).
4. End-to-end Cypress flow passes; webapp and backend unit suites pass; targeted integration tests pass with Testcontainers.
5. Migration apply and any new entity follow owner approval (Approve-then-act); rollback/forward-recovery note added to the changelog/plan.
6. No cross-service call to `orders`/`payments` exists in L1; any future L2 contract has its own owner-approved ADR and tests.

## 8. Testing and verification map

| Criterion area                                                 | Deterministic verification (implementation PRs)                                                                              |
| -------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| Backend logic, auth, ownership, ranking exclusion of affiliate | `npm run backend:unit:test --workspace mfg` (targeted `Suggestion*Test`, `SpendProfile*Test`)                                |
| DB migrations, repository queries, Testcontainers/auth wiring  | `npm run backend:integration:test --workspace mfg` (Docker required)                                                         |
| Frontend states, i18n, a11y                                    | `npm run webapp:test --workspace mfg` (targeted `Suggestions*` Vitest specs)                                                 |
| End-to-end journey (large slice)                               | `npm run e2e:headless --workspace mfg` / repo e2e flow                                                                       |
| Formatting/docs                                                | `npx prettier --check docs/superpowers/specs/2027-01-02-mfg-program-membership-suggestions-design.md` and `git diff --check` |

No implementation tests are required for this spec-only PR; only docs formatting/consistency checks apply.

## 9. Rollback and observability

- **Rollback:** each slice is additive. S1 can be removed by reverting the controller/service/UI commits with no schema change. M1/L1 migrations are forward-only: roll back application behaviour first (feature flag/config to hide suggestions) and forward-fix data with a new changelog rather than dropping columns; deletion of new tables would require an owner-approved changeset. No external side effects or third-party writes to undo.
- **Observability:** structured aggregate metrics only (`mfg.suggestions.requests`, basis/kind counters, latency, validation failures) with no personal values; server logs never include spend amounts or userKey. Errors return stable reason/error codes for client localization.

## 10. Design review checklist (advisory snapshot)

- Scope/traceability/decisions: `pass` — Issue #106 linked; goals/non-goals/options/recommendation recorded; ADR-0006 proposed.
- Architecture/boundaries: `pass` — stays inside `mfg` `service.me` + bespoke `/api/me/**`; no cross-service calls in v1; ArchUnit rules respected.
- Data/migrations/rollback: `gap` (intentional, medium/large slices) — new entities must be generated via `jhipster entity`, Liquibase registered in `master.xml`, owner-approved; sketched here only.
- Identity/security/privacy: `pass` with open questions — no card secrets, userKey server-derived, PDPL consent/deletion, affiliate neutrality; legal/regulatory sign-off needed before implementation.
- UI/microfrontends/i18n: `pass` — no new federation expose, `en`/`ar-ly` keys, RTL/a11y and UI direction recorded (owner confirmation pending).
- Testing/verification: `pass` — criteria mapped to targeted commands; eval seeds unnecessary (no prompts/skills/router change).
- Environment/delivery: `pass` — no infra/spend; Docker only for migration integration tests later.
- **Owner gates:** ADR acceptance, regulatory/commercial framing, new entity/migration approval, and `ready-for-agents` are owner-only; none applied here.

## 11. Open questions for owner (with recommended defaults)

1. **What counts as "purchase history" for v1?**
   - _Recommended default:_ user-declared monthly spend by category plus the user's own MFG activity; **not** `orders`/`payments` cross-service history or bank data. Cross-service history requires a separate ADR/issue and owner approval.
2. **Is "account" in scope (bank/deposit account suggestions)?**
   - _Recommended default:_ no. Scope v1 strictly to `CardProduct` and `MembershipProgramme`; accounts, loans and investments stay outside as regulated products (D3 non-goal 7). Ask legal/owner before widening.
3. **Card metadata gap: should we add annual fee / rewards / benefits to `CardProduct`?**
   - _Recommended default:_ not in v1; show cards only as eligibility coverage with "fee data not available". If owner wants true card value comparisons, add a separate generated entity/schema extension and ADR; do not fabricate fee data.
4. **Regulatory framing and copy approval.**
   - _Recommended default:_ keep "compare and educate" only: no "best", "guaranteed", "you should buy" or personalised financial advice; show inputs, assumptions and a "not financial advice" disclosure. Owner/legal confirms wording before M1 implementation.
5. **Held-membership tracking: is `SuggestionFeedback(ALREADY_HAVE)` enough, or do we need a `UserProgramme` entity?**
   - _Recommended default:_ start with `ALREADY_HAVE` feedback in L1; add `UserProgramme` only if users need to manage held programmes and the owner accepts another entity/migration.
6. **Affiliate/monetisation neutrality.**
   - _Recommended default:_ affiliate status must never affect ranking, inclusion or wording; affiliate links are clearly marked per D13 and only open on explicit action. Confirm this is acceptable for commercial stakeholders.
7. **`MembershipProgramme.renewalPeriod` semantics.**
   - _Recommended default:_ normalize known values (e.g. `MONTHLY`, `YEARLY`, `ANNUAL`, `12_MONTHS`) with an explicit parser/validation; if the stored format is free text, show cost only when parseable and prompt the admin to curate data rather than guessing. Owner confirms canonical values.
8. **Consent and retention for declared spend.**
   - _Recommended default:_ explicit versioned consent at first save; keep until user deletes or account deletion (D7); no separate analytics/export; no third-party sharing. Owner confirms consent copy and whether a retention cap (e.g. 24 months) is required.
9. **Anonymous experience.**
   - _Recommended default:_ allow a public, non-personalised comparison (no stored inputs); personalised suggestions require sign-in. No anonymous persistence.
10. **Cross-service purchase history (L2) go/no-go.**
    - _Recommended default:_ not now; revisit only if owner approves a separate ADR that defines user linkage in `orders`/`payments`, consent, retention, failure modes and security review.

## 12. Next gates

- **Design status:** ready for owner review (not approved; spec-only draft).
- **Trace:** Issue [#106](https://github.com/malikhan5049/myportfoliov2/issues/106) · this spec: `docs/superpowers/specs/2027-01-02-mfg-program-membership-suggestions-design.md` · proposed ADR: `docs/adr/0006-mfg-compare-and-educate-suggestions.md` (draft to be created/approved before implementation).
- **Next owner action:** answer the open questions (or accept defaults), approve/decline the compare-and-educate ADR, and choose whether to proceed with small slice S1 first. Implementation must not start until the owner records approval and creates/schedules the implementation issue(s) per the repo SDLC workflow.
