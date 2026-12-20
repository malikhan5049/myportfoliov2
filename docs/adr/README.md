# Architecture Decision Records (ADRs)

This directory is the durable store for architecture and process decisions in myportfoliov2. ADRs capture why a consequential choice was made, what it costs, and what was rejected, so future agent and human sessions do not relitigate settled decisions or lose context.

## Convention

- **Filename:** `NNNN-short-title.md` with a four-digit, monotonically increasing zero-padded number and a kebab-case title, e.g. `0001-agentic-sdlc-and-gated-autonomy.md`.
- **One decision per ADR.** If a decision changes later, add a new ADR that supersedes the old one rather than rewriting history.
- **Status values:** `Proposed` | `Accepted` | `Superseded by ADR-NNNN` | `Rejected`.
- **Header fields:** `Status`, `Date`, `Decision owner`, and links to the related spec/plan/issue.
- **Required sections:** Context, Decision, Consequences (positive; trade-offs and risks; mitigations), Alternatives considered, Follow-ups.
- **Immutability:** once `Accepted`, an ADR's decision text is not edited; corrections arrive as a new superseding ADR.
- **Approval:** moving an ADR to `Accepted` is a human gate when the change is medium/heavy or risk-flagged (see [../agentic-sdlc/approval-matrix.md](../agentic-sdlc/approval-matrix.md)).
- **Related artifacts:** link the ADR from the originating GitHub Issue and the relevant spec under `docs/superpowers/specs/`.

## Index

| ADR  | Title                                                                                            | Status   | Date       | Decision owner                    |
| ---- | ------------------------------------------------------------------------------------------------ | -------- | ---------- | --------------------------------- |
| 0001 | [Agentic SDLC with gated autonomy and deterministic CI](0001-agentic-sdlc-and-gated-autonomy.md) | Proposed | 2026-12-20 | Repository owner (solo developer) |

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
