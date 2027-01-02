# Architecture Decision Records (ADRs)

This directory is the durable store for architecture and process decisions in myportfoliov2. ADRs capture why a consequential choice was made, what it costs, and what was rejected, so future agent and human sessions do not relitigate settled decisions or lose context.

> **Optional for routine solo-dev work.** For routine implementation the spec/ADR/design approval workflow and recorded phase sign-offs are optional; write an ADR when a decision is consequential, risky or worth recording, or when the user asks. Gated actions (secrets/config/infra, DB migration apply, release/deploy, destructive actions, changing `AGENTS.md`/skills/router/this approval matrix) still require owner approval per the [approval matrix](../agentic-sdlc/approval-matrix.md).

## Convention

- **Filename:** `NNNN-short-title.md` with a four-digit, monotonically increasing zero-padded number and a kebab-case title, e.g. `0001-agentic-sdlc-and-gated-autonomy.md`.
- **One decision per ADR, with umbrella exception.** Each ADR records one decision. A foundational/umbrella ADR (e.g. ADR-0001) may list individually numbered, independently supersedable sub-decisions. To supersede one sub-decision, add a new ADR that names the umbrella ADR and the sub-decision number it supersedes (e.g. `supersedes ADR-0001 decision 6`) rather than rewriting the original; other numbered decisions remain in force.
- **Status values:** `Proposed` | `Accepted` | `Superseded by ADR-NNNN` | `Rejected`. For a partial supersession, the new ADR records the superseded sub-decision in its header/context and the umbrella ADR gains a cross-reference note without rewriting its decision text.
- **Header fields:** `Status`, `Date`, `Decision owner`, and links to the related spec/plan/issue.
- **Required sections:** Context, Decision, Consequences (positive; trade-offs and risks; mitigations), Alternatives considered, Follow-ups.
- **Immutability:** once `Accepted`, an ADR's decision text is not edited; corrections arrive as a new superseding ADR.
- **Approval:** moving an ADR to `Accepted` is the owner's decision when the change is consequential, medium/heavy or risk-flagged, or when the user asks; recorded phase-exit sign-off is not required for routine solo-dev work. Gated actions still need owner approval (see [../agentic-sdlc/approval-matrix.md](../agentic-sdlc/approval-matrix.md)).
- **Related artifacts:** link the ADR from the originating GitHub Issue and the relevant spec under `docs/superpowers/specs/`.

## Optional design and ADR guidance

- **No mandatory design or ADR gate for routine solo-dev work.** Routine implementation may proceed without a spec, ADR, design-review record or recorded phase sign-off; write these when a decision is risky, architectural or worth recording, or when the user asks.
- **When useful:** a dated spec under `docs/superpowers/specs/` clarifies non-trivial changes, and an ADR helps for consequential or risk-flagged architecture/process decisions — e.g. new service/API boundaries, cross-app contracts, data migrations, auth/identity/security changes, environment/CI/release policy, or changes to `AGENTS.md`, repo skills, router presets or the approval matrix. Cite an existing Accepted ADR when it already settles the decision; add a new ADR only to decide or supersede it.
- **Design output:** when design is used, it produces the spec, ADR(s) if useful, optional design-review notes and an implementation plan via the `writing-plans` skill. Design writes no application code, applies no migrations and deploys nothing.
- **Review:** the [design review and change-type checklists](../agentic-sdlc/design-review-checklist.md) are optional self-review aids. Gated actions still require recorded owner approval per the [approval matrix](../agentic-sdlc/approval-matrix.md).

## Index

| ADR  | Title                                                                                                                                        | Status   | Date       | Decision owner                    |
| ---- | -------------------------------------------------------------------------------------------------------------------------------------------- | -------- | ---------- | --------------------------------- |
| 0001 | [Agentic SDLC with gated autonomy and deterministic CI](0001-agentic-sdlc-and-gated-autonomy.md)                                             | Proposed | 2026-12-20 | Repository owner (solo developer) |
| 0002 | [Keep the seeded Blog cover as an in-place static SVG asset](0002-blog-app-card-cover-in-place-svg.md)                                       | Proposed | 2026-12-21 | Repository owner (solo developer) |
| 0003 | [Repo-native harness teaching mode with a user-global toggle](0003-harness-teaching-mode.md)                                                 | Proposed | 2026-12-22 | Repository owner (solo developer) |
| 0004 | [MFG timing answers use the calendar-first signal ladder](0004-mfg-calendar-first-timing-engine.md)                                          | Accepted | 2026-12-25 | Repository owner (solo developer) |
| 0005 | [MFG planned calendar occasions reuse Commitment with kind OCCASION](0005-mfg-calendar-planned-occasions.md)                                 | Accepted | 2026-12-25 | Repository owner (solo developer) |
| 0006 | [Route-scoped PWA manifests on the single gateway origin with a production-only service worker](0006-route-scoped-pwa-manifests.md)          | Proposed | 2026-12-27 | Repository owner (solo developer) |
| 0007 | [Saving strategies live in gateway with a server-side upvote and non-monetary milestone ledger](0007-saving-strategies-and-reward-ledger.md) | Proposed | 2027-01-02 | Repository owner (solo developer) |

## Template

```markdown
# ADR-NNNN: Short decision title

Status: Proposed
Date: YYYY-MM-DD
Decision owner: <owner>
Related: <links>

## Context

## Decision

## Consequences

### Positive

### Trade-offs and risks

### Mitigations

## Alternatives considered

## Follow-ups
```
