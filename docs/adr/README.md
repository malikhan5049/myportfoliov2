# Architecture Decision Records (ADRs)

This directory is the durable store for architecture and process decisions in myportfoliov2. ADRs capture why a consequential choice was made, what it costs, and what was rejected, so future agent and human sessions do not relitigate settled decisions or lose context.

## Convention

- **Filename:** `NNNN-short-title.md` with a four-digit, monotonically increasing zero-padded number and a kebab-case title, e.g. `0001-agentic-sdlc-and-gated-autonomy.md`.
- **One decision per ADR, with umbrella exception.** Each ADR records one decision. A foundational/umbrella ADR (e.g. ADR-0001) may list individually numbered, independently supersedable sub-decisions. To supersede one sub-decision, add a new ADR that names the umbrella ADR and the sub-decision number it supersedes (e.g. `supersedes ADR-0001 decision 6`) rather than rewriting the original; other numbered decisions remain in force.
- **Status values:** `Proposed` | `Accepted` | `Superseded by ADR-NNNN` | `Rejected`. For a partial supersession, the new ADR records the superseded sub-decision in its header/context and the umbrella ADR gains a cross-reference note without rewriting its decision text.
- **Header fields:** `Status`, `Date`, `Decision owner`, and links to the related spec/plan/issue.
- **Required sections:** Context, Decision, Consequences (positive; trade-offs and risks; mitigations), Alternatives considered, Follow-ups.
- **Immutability:** once `Accepted`, an ADR's decision text is not edited; corrections arrive as a new superseding ADR.
- **Approval:** moving an ADR to `Accepted` is a human gate when the change is medium/heavy or risk-flagged. Every phase exit requires recorded owner sign-off, including light tasks (see [../agentic-sdlc/approval-matrix.md](../agentic-sdlc/approval-matrix.md)).
- **Related artifacts:** link the ADR from the originating GitHub Issue and the relevant spec under `docs/superpowers/specs/`.

## Design gate and ADR threshold

- **Spec:** non-trivial changes require a dated spec under `docs/superpowers/specs/`; light tasks may use a recorded Issue/PR checklist but still require recorded owner sign-off at every phase exit.
- **ADR required:** medium/heavy or risk-flagged architecture/process decisions — for example new service/API boundaries, cross-app contracts, data migrations, auth/identity/security changes, environment/CI/release policy, or changes to `AGENTS.md`, repo skills, router presets, evals/thresholds or the approval matrix. Cite an existing Accepted ADR when it already settles the decision; add a new ADR only to decide or supersede it.
- **Design output:** spec, required ADR(s), design-review record and (after design agreement) an implementation plan via the `writing-plans` skill. Design writes no application code, applies no migrations and deploys nothing.
- **Review at exit:** apply the [design review and change-type checklists](../agentic-sdlc/design-review-checklist.md) and record owner approval in the Issue/PR trace chain.

## Index

| ADR  | Title                                                                                                  | Status   | Date       | Decision owner                    |
| ---- | ------------------------------------------------------------------------------------------------------ | -------- | ---------- | --------------------------------- |
| 0001 | [Agentic SDLC with gated autonomy and deterministic CI](0001-agentic-sdlc-and-gated-autonomy.md)       | Proposed | 2026-12-20 | Repository owner (solo developer) |
| 0002 | [Keep the seeded Blog cover as an in-place static SVG asset](0002-blog-app-card-cover-in-place-svg.md) | Proposed | 2026-12-21 | Repository owner (solo developer) |
| 0003 | [Repo-native harness teaching mode with a user-global toggle](0003-harness-teaching-mode.md)           | Proposed | 2026-12-22 | Repository owner (solo developer) |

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
