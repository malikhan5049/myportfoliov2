<!--
Concise solo-dev PR template. Summarize the change, list what was verified (actual command results), and note any risks. Never include secrets, tokens or card data. Use "N/A — <reason>" where a section does not apply.
-->

## Summary

- **Issue root:** Issues closed: Closes #ISSUE — write each real closing keyword as plain text, never inside backticks/code formatting (GitHub ignores those). List EVERY issue this PR fixes with its own closing keyword, including follow-up issues folded into the branch/PR after it opened (e.g. Closes #ROOT, Closes #FOLLOWUP); update the PR description whenever scope grows. Use Refs #ISSUE only for intentionally non-closing references. DoR sign-off + `ready-for-agents` confirmed (or owner-present session intake recorded); merging this PR closes every listed issue (final PR of a multi-PR slice also includes Closes #SLICE).
- **Spec:** `<docs/superpowers/specs/... or N/A — light-task checklist linked>`
- **ADR:** `<docs/adr/NNNN-... or N/A — existing decision cited>`
- **Plan:** `<docs/superpowers/plans/... or N/A — light task>`

## Affected apps/areas

- **Apps/areas:** `<gateway | blog | store | orders | payments | mfg | docs | infra | cross-cutting>`

## Verification

- **Targeted tests / checks run:** `<command>` → `<actual result>`
- **CI result:** `<link or N/A — docs-only / not yet run>`

## Notes / risks

- **Risks or follow-ups:** `<... / none>`
- **Out of scope / not changed:** `<... / N/A>`
- **Rollback:** `<revert commit / forward fix / N/A>`
