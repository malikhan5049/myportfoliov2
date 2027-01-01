# Retrospectives archive

## Archived retro entries

## 2026-12-25 · Ad-hoc · fix-budget-gate-options

<!-- scanned: #686c0b -->

**Headline:** Corrected budget-mode docs, documented verification ownership and the teaching-mode convention in `AGENTS.md`, and shipped mfg browser geolocation with a radius slider plus the dev static-locations override and its generator-skill notes.

**Went well:**

- Corrected the budget-mode list in `AGENTS.md` and placed the new verification-ownership subsection beside the existing task-loop and command bullets.
- Replaced the mfg city picker with browser geolocation and a radius slider, updating specs, i18n (en, ar-ly) and styles in the same branch.
- Documented the dev-only `static-locations` build-watch override in the `jhipster-create-microservice` skill alongside the five service dev configs.

**Continue:**

- Check the repo's configured prettier glob (it excludes `.html`) before formatting a changed file the script never checks.

**Stop:**

- Reflowing a whole mockup HTML document with Prettier instead of restoring its pre-existing one-line typo edit.

## 2026-12-23 · Plan 29 · feat-mfg-offer-data-readiness

<!-- scanned: #4dcc3f -->

**Headline:** Added the 23-city registry and honest nationwide seed foundation (verified Tamimi branches, documented KNOWN_GAPS) plus searchable city picker and national nearby IT coverage.

**Went well:**

- Derived the frontend city registry and labels from the shipped `cities.csv` with drift guards, and kept curated/shipped seed copies byte-identical.
- Verified every added branch against the live official store locator and kept only documented, honest `KNOWN_GAPS` for unfilled cities rather than inventing data.

**Continue:**

- Verify factual claims and source rows with live fetches and command runs before committing branch-end docs.
- Resume tool-budget-exhausted subagents with their recorded plan and a fresh budget.

**Stop:**

- Leaving a pre-existing two-city label map unnoticed in a shared detail component while adding new cities; localise through the derived registry and add a spec case.

## 2026-12-23 · Plan 28 · feat-mfg-identity-ledger

<!-- scanned: #9b34ee -->

**Headline:** Delivered Plan 3b identity and ledger end to end (anonymous merge, `/api/me/**` profile/commitment/confirm/ledger APIs, social proof badge, plan/ledger frontend and gateway wiring) with an independent review-fix pass.

**Went well:**

- Ran the plan task by task with TDD, a running ledger, whole-branch backend/webapp suites, and a review-fix pass before opening the pull request.
- Fixed the gateway edge allowlist and direct anonymous plan-load defect found by independent review with failing-then-passing tests.

**Continue:**

- Resume tool-budget-exhausted subagents with their recorded plan and a fresh budget instead of re-exploring from scratch.
- Run the full backend suite for each touched app after security or routing changes, not only targeted classes.

**Stop:**

- Treating a branch as done while the Cypress e2e path is unexecuted because the local stack is unhealthy; report the blocker explicitly and keep it in the PR.

## 2026-12-22 · Plan 27 · docs-harness-teaching-mode

<!-- scanned: #c7f630 -->

**Headline:** Added the opt-in Harness Teaching Mode (user-global `/teach` toggle, teaching skill contract, AGENTS pointer, deterministic verifier/tests and teaching eval seeds) with owner-recorded design/eval-threshold approvals and an independent review-fix loop.

**Went well:**

- Added one short `AGENTS.md` pointer beside the existing convention bullets and kept the teaching rules in a single skill instead of duplicating them across SDLC skills.
- Rebased the branch onto current `main` and recorded the owner's AC6 threshold decision on the Issue before the fresh independent re-review.

**Continue:**

- Verify Markdown inline code, relative links and off/absent/malformed coverage of document contracts with deterministic tests instead of substring checks alone.
- Resume an implementation subagent that exhausted its tool budget with its recorded plan and a fresh budget instead of re-exploring from scratch.

**Stop:**

- Letting malformed inline-code Markdown or broken relative links reach independent review because document contracts were checked only by substrings.

## 2026-12-22 · Plan 26 · docs-mfg-identity-ledger-plan

<!-- scanned: #c8d3b7 -->

**Headline:** Added the 562-line Plan 3b identity and ledger implementation plan as a docs-only change, rebased onto current `main` before its pull request.

**Went well:**

- Plan 3b pins the design spec sections, global constraints, review focus and builder decisions before its ten implementation tasks.
- Rebased the single docs commit over 12 newer `main` commits without conflicts and kept the pull request docs-only.

**Continue:**

- Rebase a parked branch onto current `main` and verify changed-file formatting before opening its pull request.

**Stop:**

- Leaving an unpushed branch commit in a worktree whose directory name belongs to a different branch (`feat/mfg-lifecycle-defects` held `docs/mfg-identity-ledger-plan`).

## 2026-12-21 · Plan 25 · feat-blog-app-card-cover-artwork

<!-- scanned: #520c68 -->

**Headline:** Replaced the seeded Blog app card cover with a hand-authored blog-journal SVG at the existing `/content/images/landing-blog-cover.svg` path, guarded by a Vitest asset test and recorded in spec/ADR-0002/plan — verified by the full gateway webapp suite, gateway backend suite, Vite build, format/security checks and secret scan.

**Went well:**

- Checking the Issue screenshot against the seeded assets showed the dedicated `landing-blog-cover.svg` was already in use, so replacing the artwork in place avoided a Liquibase changeset and kept seeded URLs and rollback predicates intact.
- Watching the new Vitest asset guard fail on the missing `data-artwork` marker before replacing the SVG proved the test covers the new artwork; the full gateway webapp suite (58 files / 578 tests), backend suite and build stayed green.
- Rebasing onto the owner-updated `main` and rerunning gateway checks kept the diff limited to the docs, ADR index, SVG and one test.

**Continue:**

- Keep seeded static asset artwork at the existing URL when changelog rollback predicates and test URL constants depend on it.
- Rerun affected app suites after rebasing a feature branch onto new `main` commits from other sessions.

**Stop:**

- Proposing a database migration or new changeset for purely visual artwork when the seeded path can stay unchanged.
- Claiming the changed-file format script passed locally on Windows when `npx.cmd` spawn fails; verify formatting directly with Prettier and rely on CI for the wrapper.

## 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle

<!-- scanned: #9b27b3 -->

**Headline:** Fixed the dead cards/map toggle on the mfg home when a city has no nearby offers, and seeded a Khobar branch so the fresh Tamimi CORE flyers resolve nearby there.

**Went well:**

- Traced the dead toggle through state, rendered conditional, CSS and the Khobar seed data before editing, ruling out the map component and lazy loader.
- Hid the Cards/Map toggle when nearby offers are empty and added a translated empty-nearby state with a red-first frontend test.
- Added a Khobar branch for an existing merchant-wide CORE merchant rather than a new CORE offer row, keeping the seed contract's 15-row cap and drift guard intact.

**Continue:**

- Check whether a branch's pull request already merged and its remote branch was deleted before finishing; cut the follow-up fix branch from current main.
- Run the full mfg webapp and backend suites after the fix wave before opening the pull request.

**Stop:**

- Leaving a UI control visible and clickable when its data section renders nothing, so the toggle appears active with no effect.

## 2026-12-21 · Plan 24 · chore-retro-defer-evaluate-historical

<!-- scanned: #cbff2a -->

**Headline:** Applied the owner decision to defer `evaluate-historical-requirements-at-pre-change-snapshot` and verified the newly configured GitHub gates via read-only API checks — flagged an extra required-check entry and the environment branch-policy gap for owner correction.

**Went well:**

- Recorded the deferral without changing the lesson count, target or open source links.
- Verified the `protect-main` ruleset, protected `release` environment and `ready-for-agents` label with read-only `gh api` checks instead of assuming the UI steps matched.

**Continue:**

- Re-list `evaluate-historical-requirements-at-pre-change-snapshot` as deferred in the next branch-end batch.

**Stop:**

- Treating a "Protected branches only" environment policy as branch protection when `main` is protected by a ruleset only.

## 2026-12-21 · Plan 18 · feat-mfg-offer-map

<!-- scanned: #179c4c -->

**Headline:** Implemented Plan 3a.6 offer map view — persisted cards/map toggle on landing and browse, lazily loaded MapLibre map with MapTiler/OSM fallback, live vehicle marker with heading, nearby branch pins with ResultCard popup, nullable branch coordinates in the nearby API, and hardened Cypress coverage — verified by the full mfg backend suite, 464 frontend tests, Vite build, and two review passes.

**Went well:**

- Adding nullable branch coordinates to the existing nearby `OfferSummary` mapping with typed `NULL` online columns kept nearby and online queries consistent and covered by repository integration assertions.
- Splitting MapLibre into its own Vite vendor chunk with a lazy `OfferMap` loader kept the map bundle out of the initial cards load and gave chunk-load failures a translated fallback.
- The final review's four Important findings — vehicle heading, throwing `localStorage` access, lazy chunk rejection fallback and headless WebGL e2e risk — were fixed with targeted tests before the PR.

**Continue:**

- Run the full touched-app test suites and build after review-fix waves before opening the pull request.
- Give fix waves a per-finding plan and resume the same implementation subagent when it hits its tool budget.

**Stop:**

- Relying on a summarized spec section instead of quoting each pinned requirement into the implementation plan; the missed vehicle-heading requirement surfaced only in review.

## 2026-12-21 · Plan 23 · chore-retro-close-materialized-standing

<!-- scanned: #815f0b -->

**Headline:** Closed out the materialization bookkeeping by moving the already-materialized `resume-exhausted-subagent-with-plan` lesson out of Standing lessons and restoring count ordering — verified by Prettier, changed-file format, validators and secret scan.

**Went well:**

- Removed the stale standing copy left behind when PR #39 materialized the lesson; the materialized entry and its three closed source links remain under Materialized lessons.
- Re-sorted the five active slots by descending count, placing evaluate-historical-requirements-at-pre-change-snapshot above the count-1 candidate.

**Continue:**

- resume-exhausted-subagent-with-plan is materialized and lives only in Materialized lessons; the remaining standing list holds three deferred lessons, one ready lesson (evaluate-historical-requirements-at-pre-change-snapshot) and one candidate.

**Stop:**

- Leaving a ready copy in Standing lessons after the same lesson is recorded as materialized.

## 2026-12-21 · Plan 22 · docs-agentic-sdlc-module-7

<!-- scanned: #3a2dd8 -->

**Headline:** Added the Module 7 operating manual, maturity rubric and capstone/audit walkthrough checklist, consolidating roles, gates, policies, runbooks and open gaps — verified by Prettier and link checks; capstone execution and owner-recorded maturity scoring remain open.

**Went well:**

- Consolidating roles, gates, policies, runbooks, eval/cost status and RACI in one linked operating manual instead of duplicating rules.
- Scoring every phase and layer provisionally while separating existing evidence from next-level gaps.
- Keeping the capstone checklist explicit so unexecuted deploy, rollback and Kubernetes validation are not claimed complete.

**Continue:**

- Use the maturity rubric to pick the lowest-scoring area and create owner-approved Issues for missing evidence.
- Run one real capstone Issue through every gate before claiming operational L3.

**Stop:**

- Marking the project L4/self-improving when eval/cost telemetry, capstone and rollback drill are not yet measured.
- Closing owner gates or claiming release/K8s deployment without recorded target evidence.

## 2026-12-21 · Plan 21 · docs-agentic-sdlc-module-6

<!-- scanned: #ae82de -->

**Headline:** Added the Module 6 maintenance and incident playbook, observability and cost policy with initial caps/kill switch, Dependabot stay-disabled decision and ledger linkage — verified by Prettier and repo path checks.

**Went well:**

- Keeping maintenance and incident actions read-only or owner-gated while defining severity, rollback and post-incident review.
- Recording explicit initial cost caps/kill switch and honest N/A ledger metrics instead of inventing usage export.
- Documenting the Dependabot stay-disabled decision without touching its config or enabling bot PRs.

**Continue:**

- Track metrics from existing PR/CI/ledger/retro artifacts and review monthly before changing thresholds.
- Turn production failures into regression tests or local eval seeds before closing incidents.

**Stop:**

- Enabling Dependabot or extra telemetry/automation without recorded owner approval.
- Treating guessed token/cost figures or static docs as measured observability.

## 2026-12-21 · Plan 20 · docs-agentic-sdlc-module-5

<!-- scanned: #eabc9c -->

**Headline:** Added the Module 5 release runbook, protected manual release preflight workflow, release manifest generator and Skaffold all-app config update — verified by Prettier and manifest script checks; live image publication/deploy and Kubernetes validation remain owner-gated and not runtime-verified.

**Went well:**

- Writing the release runbook with explicit owner gates, Compose smoke checks, rollback and a release-record template.
- Making the manual preflight build the apps/Jib images and upload a manifest without adding registry pushes, secrets or deploy automation ahead of owner approval.
- Updating Skaffold to the current schema and all six app artifacts while keeping Kubernetes claims to manifest validation only.

**Continue:**

- Keep local Compose as the configured production target and Kubernetes validate-only until a real host/cluster/domain is chosen.
- Run the release preflight on a clean green main commit and record its output in the Issue release record.

**Stop:**

- Claiming release/deploy or Kubernetes validation from static file changes without running the commands with the target tooling.
- Publishing tags/images or deploying automatically without recorded owner approval.

## 2026-12-21 · Plan 19 · docs-agentic-sdlc-module-4

<!-- scanned: #9c229e -->

**Headline:** Added the minimal PR CI gate, secret and dependency security scan, changed-file format check with immutable retro-log exclusion, and eval seed index — verified by six new Node tests, the validator suite, Prettier and secret scan.

**Went well:**

- Splitting CI into scope, validate and affected-app matrix jobs so docs-only PRs skip expensive app suites.
- Excluding immutable retrospective logs from the changed-file format gate instead of reformatting historical entries.
- Testing path classification, format filtering and secret patterns before committing workflow helpers.

**Continue:**

- Keep workflow YAML a thin caller of root scripts and standard npm/Gradle commands.
- Run the same security, format and validator scripts locally and in CI.

**Stop:**

- Adding Sonar, CodeQL, e2e-in-PR, scheduled jobs, SBOM or Dependabot before owner approval; keep active-development CI minimal.
- Fixing pre-existing root Prettier debt or reformatting retrospective history to make a format gate pass.

## 2026-12-21 · Plan 18 · docs-agentic-sdlc-module-3

<!-- scanned: #272c53 -->

**Headline:** Delivered the Module 3 Development foundation — development skill and handoff template, PR template, tool/action policy, implementer/reviewer tiering with independent reviewer skill, and manual cost ledger baseline — verified by Prettier and repo path checks.

**Went well:**

- Extending the existing phase skills and PR template with guardrail checklists instead of creating another process store.
- Giving the implementer and independent reviewer separate fresh-session roles and tier defaults while keeping every design/read-only gate explicit.
- Starting the manual cost ledger with honest N/A usage/cost cells and the interim stop rule rather than inventing measurements.

**Continue:**

- Keep write scope limited to the current feature worktree; read-only triage, design and review skills return drafts instead of editing.
- Resolve reviewer findings test-first and verify the whole branch before opening the PR.

**Stop:**

- Filling ledger or evidence cells with guessed numbers when harness usage export is unavailable.
- Allowing a skill to self-approve or bypass recorded owner gates.

## 2026-12-20 · Plan 15 · feat-mfg-offer-lifecycle

<!-- scanned: #364956 -->

**Headline:** Implemented Plan 3a.5 offer lifecycle foundation — governance ADR, materialized expiry/withdrawal/history, locked hourly ready-marker file-drop ingestion with run persistence and metrics, and read-time CORE freshness TTL — verified by the full mfg backend suite on the final-review-hardened HEAD.

**Went well:**

- Resolving the six owner decisions before planning fixed hourly ready-marker file-drop ingestion, 7-day CORE freshness TTL, soft history and single-replica advisory locks up front, so the plan carried exact schema, SQL predicates, config defaults and test-profile values.
- Running the full mfg backend suite before and after the final-review fix wave verified all unit and integration tests; task reviews plus the final whole-branch review's one fix wave closed a Critical and five Important findings.
- Keeping fixed-date seed fixtures servable by disabling the scheduler and using a long TTL in the test profile, while a dedicated relative-timestamp IT pinned the 7-day freshness boundary.

**Continue:**

- Resume a tool-budget-exhausted implementation subagent with its recorded plan and a fresh budget instead of re-exploring from scratch.
- Give a final-review fix wave one fixer with a prepared per-finding plan and resume that same session for verification and commit.

**Stop:**

- Starting implementation subagent tasks without enough budget to reach edits, tests and commit in one turn — most tasks needed a resume.
- Chaining ingestion with flatMap so a thrown ingestion error skipped reconciliation; the final review caught it and the fix made reconciliation run before propagating the error.

## 2026-12-20 · Plan 17 · docs-agentic-sdlc-module-2

<!-- scanned: #0d2e85 -->

**Headline:** Delivered the Module 2 Design phase foundation — extended the ADR/design gate with review and change-type checklists, a read-only design skill, and seeded design evals with rubric and validator — verified by 10 design-eval tests, Prettier, and a passing five-case design smoke.

**Went well:**

- Extending the existing ADR convention and folding threat/compliance checks into one design-review checklist instead of creating duplicate templates or a second store.
- Keeping the design skill read-only and gated on recorded DoR sign-off, label, owner questions and security decisions; all five design eval reports had no hard fails.
- Running historical design evals at true pre-change commits with only six process files overlaid, then scoring all five cases without a hard fail.

**Continue:**

- Keep phase skills read-only until owner sign-off; return drafts and explicit owner questions instead of editing code or self-approving.
- Apply spec/ADR thresholds per risk flag and cite existing accepted ADRs/specs/checklists before proposing new ones.
- Verify eval seed metadata structurally (source paths and base commits) so cases cannot silently drift to contaminated snapshots.

**Stop:**

- Creating a parallel design checklist or second ADR store when existing conventions can be extended; duplicate guidance drifts.
- Treating an approved Issue as automatically ready for design exit when genuine state, authority or scope questions remain unresolved.

## 2026-12-20 · Plan 16 · docs-agentic-sdlc-module-1

<!-- scanned: #ee4059 -->

**Headline:** Delivered the Module 1 planning foundation — feature Issue Form + DoR flow, read-only triage skill, and seeded triage eval set with rubric and deterministic validators — verified by 17 script tests, both validators and targeted Prettier, with the eight-case triage smoke passing after snapshot and verdict-schema corrections.

**Went well:**

- Writing validators test-first caught a missing schema check and validator message mismatch before they reached the seed data.
- Rebuilding historical eval snapshots at true pre-feature commits after the first smoke exposed answer leakage, then widening acceptable verdicts when the skill correctly escalated security-flagged cases.
- Keeping the triage skill read-only with explicit untrusted-input, owner-only label and stop/escalate rules; all eight smoke reports recorded no hard fails.

**Continue:**

- Evaluate historical requirements at a pre-change snapshot with only current process overlays, never against today's tree.
- Keep issue-form/eval validators as single-source scripts invoked by package scripts; declare direct dependencies when a script imports them.
- Calibrate eval rubric verdicts after observing real skill behavior; accept owner-decision escalation where security flags require it.

**Stop:**

- Running a historical agent evaluation against the current tree or a post-feature snapshot; answer leakage produces false contradictions and wasted reruns.
- Forcing a single `not ready` verdict when a security-sensitive flag requires owner escalation; accept `blocked` where the skill's stop conditions apply.

## 2026-12-20 · Plan 15 · docs-agentic-sdlc-module-0

<!-- scanned: #8c12f7 -->

**Headline:** Delivered the Module 0 agentic SDLC foundations — architecture spec, baseline report, ADR store plus ADR-0001, and approval matrix — verified by targeted Prettier checks and independent review, then encoded the owner's minimal-CI, security-scan, no-duplication and deferred-Dependabot constraints.

**Went well:**

- Verifying baseline inventory and counts with commands before publishing, then fixing the independent review's findings against the files.
- Recording the owner's mid-review constraints — minimal CI, no duplicated automation, security scan retained, Dependabot deferred — in the spec, ADR and baseline in the same branch.
- Tracing a historical spec/plan exposed that PR linkage and Issue/ADR records were not verifiable from the repo, naming the traceability gaps to close in M1 and M2.

**Continue:**

- Make CI a thin caller of existing repo scripts and delete any duplicate command definition before adding new automation.
- Keep active-development CI minimal: retain the minimal security scan while Sonar, CodeQL, e2e in PRs, scheduled jobs, SBOM/provenance and Dependabot remain deferred until the owner decides.
- Update the governing spec, ADR and baseline together when an owner constraint changes instead of leaving it in chat.

**Stop:**

- Letting non-essential CI gates or dependency-update bots creep into the active-development gate by default.
- Assuming a skill's normal behaviour proves a historical change has a PR or Issue link; verify the link from repository evidence.

## 2026-12-20 · Plan 14 · feat-mfg-lifecycle-defects

<!-- scanned: #f3fbf4 -->

**Headline:** Fixed the two immediate MFG lifecycle defects — GET-only gateway permitAll for anonymous mfg browse and a reactive transaction around offer child replacement — and brought the mfg timeline and root AGENTS.md workflow rules up to date, verified by the full mfg and gateway backend suites.

**Went well:**

- Encoding the gateway public surface as GET-only `permitAll` mirroring mfg's allowlist, with negative controls proving POST and protected routes still return 401.
- Proving child-replacement rollback by failing the re-import on an oversized `eligibility_rule.text_en` after both deletes; the pre-fix test left zero windows and the `TransactionalOperator` wrap restored the old window and rule.
- Updating the mfg timeline from git history (PR #30/#31, Plan 13 retro, committed 3a.5/3a.6) and adding the branch-finish update trigger to root `AGENTS.md`.

**Continue:**

- Resume an implementation subagent that hits its tool budget by sending back its recorded plan and a fresh budget instead of re-exploring from scratch.

**Stop:**

- Leaving the timeline's snapshot stale after merges — it still said 3a was unmerged and the 3a.5 backlog was uncommitted after PR #30 landed.

## 2026-12-20 · Plan 13 · feat-mfg-consumer-core

<!-- scanned: #226542 -->

**Headline:** Delivered the anonymous MFG consumer core and role-aware landing — public browse/detail/catalogue APIs behind a token-bucket rate limit, CORE seed and dataset-tier schema, browse and detail microfrontends with Arabic fallback, and role-filtered gateway card links — verified by 523 mfg and 126 gateway backend tests plus 1,549 frontend tests across six workspaces.

**Went well:**

- Locking generated entity endpoints to ROLE_ADMIN with a derived access-control matrix test and one enumerated public GET allowlist.
- Curating the Riyadh and Khobar CORE seed with a derived contract test and a real ST_DWithin/GiST proof instead of frozen assertions.
- Filtering gateway app card menu links by authority metadata while deriving admin landing shortcuts from generated entities/menu.tsx.
- Running the whole per-app backend suites at branch end surfaced a pre-existing gateway test-order leak: AppCardResourceIT cleanup deleted the seeded mfg card because its preserved-key list omitted mfg.

**Continue:**

- Derive seeded-key allowlists and contract assertions from the seed or changelog source rather than hand-maintained copies.
- When a branch-end suite fails in an untouched app, diff the failing files against main to prove pre-existing status before deciding the fix.
- Exercise the ar-ly fallback with an explicit English-title plus D17 badge test so missing Arabic never renders an empty title.

**Stop:**

- Adding a seeded service card without updating every test cleanup list that preserves seeded rows; the stale AppCardResourceIT list broke a later integration test.
- Reporting a delegated test run from its summary alone without checking the saved output when the gate times out on a long workspace command.

## 2026-12-14 · Plan 12 · mfg-offer-pipeline

<!-- scanned: #777e22 -->

**Headline:** The mfg service gained the whole offer pipeline — indexed source keys, typed CSV drafts, a reference registry, tier-scoped upsert and withdrawal, spatial nearby resolution and the admin upload runner — verified by 323 integration tests and 120 unit tests, with a heavy review's one Critical and six Important defects fixed test-first.

**Went well:**

- A full-suite run caught 78 failures that every targeted class run had missed, because the shared reused Testcontainer leaked reference data into the generated suites' fixed-slug fixtures.
- Separating RED from GREEN with a real failing assertion exposed that the plan's `valid_to` test asserted through `AT TIME ZONE 'UTC'` on a naive column, which renders in the session zone and would pass only on a UTC host.
- The review's highest-value finding (the reference key index read from a build-time relative path) was in code no plan task questioned, and the classpath fallback made the packaged app correct without touching a generated file.

**Continue:**

- Run the entire integration suite, never only the classes a task touched, before calling a task or branch done.
- Pin a naive-UTC timestamp contract in one sentence and make every SQL predicate repeat it, rather than relying on the host's timezone.

**Stop:**

- Editing a generated `*ResourceIT` to make a test pass; the fix belonged in our own test classes, and the edits were reverted.

## 2026-12-13 · Plan 11 · mfg-foundation

<!-- scanned: #eb9396 -->

**Headline:** The sixth application went from JDL to a wired, PostGIS-backed, bilingual microfrontend, and every generator trap it exposed is now written down.

**Went well:**

- Reuse the reference app's sign-in redirect fix instead of rediscovering it: the ported getLoginUrl returns a root-relative /sign-in.
- Dry-run a JDL before writing it: the first run surfaced the relationship syntax error in seconds instead of after a full regeneration.
- Register a remote before its routes exist, so the wiring guard fails on five named assertions instead of passing silently.
- Prove a database extension with real queries (postgis_version and SRID 4326) instead of an assertion that returns true.
- Record each generator trap in mfg/AGENTS.md beside the existing facts about the same generator, not in a new section.
- Write the JDL and ar-ly conventions into mfg/AGENTS.md in the change that established them.

**Continue:**

- Generate a new service and its entities in the same JDL pass: creation is the only moment the JDL can do it.
- Diff a new app against a reference app before porting its shell, so the port follows the reference implementation.
- Verify a delegated workstream with commands when it ends before running any.

**Stop:**

- Chain node -e one-liners inside double-quoted PowerShell: the shell expands $1 and $2, and a JSON repair silently corrupted the file.
- Treat a JDL languages list as proof the non-native bundle was generated: enableTranslation defaults to false.

## 2026-12-12 · Ad-hoc · generated-entity-contract-guards

<!-- scanned: #8fa6ab -->

**Headline:** Wrote the generated-entity contract guard convention into `AGENTS.md` after recon showed all four remotes already test hand-written landing links against the generated entity menu, and closed the deferred lesson's four sources.

**Went well:**

- Checking what the repo already did before writing the rule, and finding the guard existed in all four remotes, so the change stayed documentation-only.

**Continue:**

- Keeping the rule beside the generated-entity-test convention it extends instead of opening a new section.
- Compare a hand-written contract to the generated source it mirrors (`entities/menu.tsx`, `entities/routes.tsx`) instead of a frozen copy of the generator's output.

**Stop:**

- Leaving a cross-cutting convention unwritten while the practice ships in one app — the payments derive pattern had no repo rule, so the earlier zero-entity guard broke on the first generated entity.

## 2026-12-12 · Ad-hoc · agents-md-retro-lessons

<!-- scanned: #630820 -->

**Headline:** Materialized the two queued retro lessons into root `AGENTS.md` — a config-metadata check beside the Boot 4.1 paragraph and a login-expiry-clock convention — and closed all eleven source links, verified by Prettier and a read-back of the lesson moves.

**Went well:**

- Splitting the rules by topic — the property rule joined the paragraph that already teaches Boot 4.1 naming instead of starting a new section.
- Verifying each edit from a zero-match baseline to a one-match check before committing, so placement was proven rather than assumed.

**Continue:**

- Cut a queue-drain branch from the merged base (`origin/main` after the queuing PR), never from the queuing branch.
- Close a lesson's source links in the same commit that moves it to Materialized.

**Stop:**

- Leaving `ready` lessons queued past a branch end, where the batch must list them as overdue.

## 2026-12-12 · Plan 10 · site-footer

<!-- scanned: #4aef6e -->

**Headline:** Replaced the gateway footer stub with a single-row site footer generated from the service catalog, and repaired every sign-out/sign-in round trip so users return to the exact page and service scope; verified by the frontend suite and a clean Prettier check.

**Went well:**

- Root-causing the forced re-login to Spring Security 7.1’s refresh handler rotating the WebSession, then fixing it by bumping Boot to 4.1.3 with an app-level oidcUserService instead of masking the 401s.
- Reproducing each sign-out/sign-in round trip as a failing test — exact path, query string and service scope — before changing the redirect code.
- Generating the footer from the service catalog instead of extending the stub, so the single row tracks the services it links.

**Continue:**

- Read a framework’s default handler behaviour — session rotation, authority mapping — when a session misbehaves, before adding app-level workarounds.
- Assert the exact destination URL and service scope a sign-in returns to, not merely that it returns somewhere.
- Update the shell’s header, footer and brand from the active service scope rather than hardcoded roots.

**Stop:**

- Assuming a refresh-token grant preserves the application’s roles and the web session id.
- Hardcoding shell chrome links to '/' while the active service scope is known.

## 2026-12-12 · Ad-hoc · agents-md-retro-lessons

<!-- scanned: #630820 -->

**Headline:** Materialized the two queued retro lessons into root `AGENTS.md` — a config-metadata check beside the Boot 4.1 paragraph and a login-expiry-clock convention — and closed all eleven source links, verified by Prettier and a read-back of the lesson moves.

**Went well:**

- Splitting the rules by topic — the property rule joined the paragraph that already teaches Boot 4.1 naming instead of starting a new section.
- Verifying each edit from a zero-match baseline to a one-match check before committing, so placement was proven rather than assumed.

**Continue:**

- Cut a queue-drain branch from the merged base (`origin/main` after the queuing PR), never from the queuing branch.
- Close a lesson's source links in the same commit that moves it to Materialized.

**Stop:**

- Leaving `ready` lessons queued past a branch end, where the batch must list them as overdue.

<!-- Older entries moved here from the main retro file, newest first. -->

## 2026-12-11 · Plan 9 · fix-docker-compose-runtime

<!-- scanned: #3835f2 -->

**Headline:** Rebuilt the gateway service catalog around a dense default — a two-band top area, a short full-width cover strip, whole-card click, the status pill moved into the card header and a real compact density — verified by 396 passing frontend tests, a clean Prettier check and a green Vite build.

**Went well:**

- Refusing the image generator when it failed on billing and screenshotting a real HTML mockup instead, so the design review judged exact pixels rather than an approximation.
- Running a builder check against the real source before any code, which caught that the card's engagement footer would have sat under the new click overlay, so upvote would have opened the service.
- Splitting the work into seven task-scoped reviews with a fresh reviewer each time, which caught two defects no test could see: a new `z-index` trapping the kebab dropdown under the title band, and the header's grayscale filter trapping every control under the click overlay.
- Accepting an implementer's proof that the plan's own tag-cap CSS was wrong, and taking the `:not(.app-card-tag--more)` fix instead of following the plan into a permanently hidden `+N` chip.

**Continue:**

- Check a CSS mechanism against its real ancestors — `overflow`, `filter`, `z-index`, stacking contexts — before writing it into a plan; both `stretched-link` and the grayscale filter were plausible and wrong.
- Assert the user-visible effect of a default you change, not only the constant, or the escape hatch can break behind a green suite.
- Re-check a hand-written selector against the rendered DOM shape, because `nth-child` counts the element you just added.

**Stop:**

- Dispatching implementers without budget headroom for the commit and report; three tasks ended uncommitted and had to be finished separately.
- Treating "the tests pass" as evidence about layout — jsdom computes no cascade, so stacking and wrapping claims still need a browser.

## 2026-12-09 · Ad-hoc · expired-session-redirect-host

<!-- scanned: #3931b4 -->

**Headline:** Root-caused idle-session 302s to Keycloak advertising its internal Docker host plus XHR paths that redirected to the IdP, and fixed both so the browser reaches the public Keycloak URL and expired calls fail with 401.

**Went well:**

- Reproduced the 302 and CSP failure with curl against the running compose stack, after confirming the stack's compose file from container labels.
- Read the Spring Boot 4.1.1 mapper bytecode to prove an explicit provider authorization URI overrides the discovered one while token, JWKS and issuer stay internal.
- Re-verified every affected path on the rebuilt image: IdP redirect to localhost, chunk 200, API 401, health 200.

**Continue:**

- Measure the effective session timeout for the running profile before treating an idle login failure as a defect (compose runs prod at 30m, dev sets 4h).
- Keep browser-facing OIDC endpoints on the host the browser can reach while discovery, token and JWKS stay on the internal service name.
- Permit the microfrontend build-asset paths the manifest actually serves (`/services/*/assets/**`) and return 401 for XHR paths instead of redirecting them to the IdP.

**Stop:**

- Blaming the CSP for a redirect whose target host the browser cannot resolve.
- Leaving non-`/api` XHR paths on the redirect entry point, where their 302 can never be followed by a fetch.

## 2026-12-07 · Ad-hoc · docker-compose-runtime-fixes

<!-- scanned: #7ef0b7 -->

**Headline:** Root-caused four docker-compose symptoms to a Boot 4 property rename, stale seeded service links and missing production assets, then fixed them and verified each against the built artifacts and the running stack.

**Went well:**

- Treating the store's `localhost` address as evidence and confirming the Boot 4 property move from the `spring-boot-mongodb-4.1.1` configuration metadata.
- Running the new changeset on a Testcontainers PostgreSQL and the store jar on the compose network before claiming the fixes worked.
- Proving the covers were in the built jar under `BOOT-INF/classes/static/content/images` instead of trusting the dev server.

**Continue:**

- Read the framework's configuration metadata when an env override is silently ignored.
- Verify a production asset from the built jar or container before calling it fixed.
- Check which host ports compose publishes before treating an unreachable service as a bug.

**Stop:**

- Renaming an app config key to match an env var without checking which property name the framework version binds.
- Assuming `npm run watch` proves production asset paths resolve.

## 2026-12-06 · Ad-hoc · payments-landing-menu-drift

<!-- scanned: #3be26d -->

**Headline:** Restored the throwaway `Payment` entity and made the payments app card derive its links from the generated entity menu, so the gateway card shows Payment and future entities need no manual edit.

**Went well:**

- Traced a source-missing entity to a deliberate throwaway cleanup and found the gitignored build still serving it.
- Drove the change through per-task implement and review loops, then caught the tracked coverage artifacts and a dropped assertion in the final review.
- Derived the card links from the generated entity menu, so the next generated entity needs no manual edit.

**Continue:**

- Compare a UI-visible entity against source and build output before assuming the source tree is the whole story.
- Assert guards against generated source instead of a hand-coded empty list.
- Check an internal card's link source — the remote's landing-menu-links payload — before treating 'No menu links' as a wiring bug.

**Stop:**

- Treating a flyout entry as proof the entity exists in source.
- Hand-maintaining a per-service contract the generator can produce.

## 2026-12-06 · Ad-hoc · payments-entity-skill-validation

<!-- scanned: #92f5b8 -->

**Headline:** Validated the entity sub-generator end to end in `payments` with a throwaway `Payment` entity — generator, Liquibase registration, 61/61 backend tests, ESLint and Prettier green — and surfaced that the hand-written landing guard fails as soon as payments has any entity.

**Went well:**

- Proved the generator's real output paths (`entities/payments/payment/` and `paymentsPayment.json`) before trusting the plan's guessed layout.
- Read per-class JUnit counts from the backend run instead of trusting the BUILD SUCCESSFUL line alone.
- Treated the drift-guard failure as the finding and left the hand-written landing spec untouched.

**Continue:**

- Derive generated file paths from an existing generated entity in a sibling app before writing existence checks.
- Pass `--force` with `--regenerate` when the entity generator would rewrite a needle file such as `master.xml`.

**Stop:**

- Writing acceptance paths from expectation where the microservice `clientRootFolder` prefix changes them.
- Assuming a throwaway validation leaves the suite green when a repo-level guard encodes the entity-free state.

## 2026-12-05 · Ad-hoc · dev-session-timeout

<!-- scanned: #7ba6ab -->

**Headline:** Root-caused local re-logins after ~30 minutes idle to the gateway WebSession and Keycloak SSO idle clocks, then raised both to 4 hours in dev config and in the running realm.

**Went well:**

- Correlated the reported ~30-minute idle failure with the two 30-minute clocks (Spring reactive session default and Keycloak `ssoSessionIdleTimeout`) before editing any config.
- Checked which compose project was actually running (`gateway-keycloak-1`) before choosing which realm copy to change.
- Applied the realm change through the Keycloak Admin API and read the values back, so the running instance matched the committed config without a data wipe.

**Continue:**

- Measure how long a session had been idle, and align every expiry clock (gateway session timeout and IdP SSO idle) that expires the same login, before changing config.
- Confirm a config change is picked up by the running instance, not just present in the file.

**Stop:**

- Raising only the IdP SSO timeout or only the gateway session timeout when both expire the same login.

## 2026-12-03 · Ad-hoc · orders-postgres-host-port

<!-- scanned: #edb763 -->

**Headline:** Moved orders' PostgreSQL from the gateway-colliding host port 5432 to 5433 and taught the microservice skill to derive the next free datastore host port.

**Went well:**

- Mapped every host-port reference with grep before editing so the port change and connection URLs stayed in sync.
- Kept container-internal and Kubernetes ports at the datastore default while moving only the host publish.
- Proved the skill edit with the same scenario before and after the change instead of trusting a read-back.

**Continue:**

- Derive the next free host port when an earlier service already publishes the same datastore.
- Update every localhost connection URL together with the published host port.

**Stop:**

- Reusing an earlier service datastore host port because both services use the same database engine.

## 2026-12-03 · Plan 8 · orders-microservice

<!-- scanned: #ccf036 -->

**Headline:** Added the `orders` microservice (PostgreSQL + Liquibase, React microfrontend, `Order` entity) and wired it through the gateway, compose, Kubernetes, the service catalog and the docs.

**Went well:**

- Scaffolded the app JDL-first, then added the entity with the entity sub-generator so each step stayed with its own generator.
- Split the convergence checklist into four parallel batches partitioned by file ownership, so no batch edited another's files.

**Continue:**

- Re-run the browser build, Vitest, Gradle unit and integration tests, and the asset scripts as the final whole-branch verification.
- Check a suspected formatting or lint regression against a pristine HEAD copy before attributing it to the change.

**Stop:**

- Passing a root-level single-application JDL to jhipster jdl, which generates in place at the JDL file's directory.
- Treating a verification-gate timeout as a passing acceptance result.

## 2026-12-02 · Ad-hoc · keycloak-persist-data

<!-- scanned: #aaf992 -->

**Headline:** Persisted Keycloak's dev H2 database in a named volume across all compose entrypoints and made teardown data-safe after a container recreation wiped a registered account.

**Went well:**

- Identified the live stack's defining compose file from container labels instead of the documented entrypoint.
- Proved persistence with a probe user surviving a forced container recreation, then deleted it.
- The review loop surfaced the identical bug in blog/store and the data-wiping teardown scripts before merge.

**Continue:**

- Verify reviewer findings against the actual files before applying the fixes.
- Check container labels to find the compose file that defines a running stack before editing compose files.

**Stop:**

- Assuming the documented compose entrypoint is the one actually running.
- Persisting service data while leaving `down -v` as the everyday teardown.

## 2026-11-30 · Plan 7 · app-card-cover-upload

<!-- scanned: #1dfb49 -->

**Headline:** Added server-persisted cover-image uploads for catalog cards with admin-only editing, a widened column, default covers, and end-to-end size limits.

**Went well:**

- Caught a vacuous re-selection test by deleting the production line it claimed to guard, then strengthened it to fail without that line.
- Derived the Spring Boot 4 codec property from the resolved jar's configuration metadata instead of guessing the key.
- Replaced a Liquibase rollback-then-reapply assertion with deterministic rollback-only assertions after measuring the library's warm-JVM behaviour.

**Continue:**

- Verify framework property renames and reviewer claims with a command against the real artifact before changing code or config.
- Run the affected integration tests independently after a delegated task reports green.

**Stop:**

- Reusing one Liquibase instance and warm database state for rollback-then-reapply assertions.
- Encoding an absence check as a `fileExists` acceptance rule on a path known to be missing.

## 2026-11-30 · Plan 6 · admin-app-form-dropdowns

<!-- scanned: #ad7f44 -->

**Headline:** Replaced the admin add-service form's free-text Classification and Developer fields with data-backed selects and added dimmed example placeholders for Menu links and Tags.

**Went well:**

- Checked every reviewer finding against the actual consuming code before applying a fix.
- Ran all three tasks through tests and a fresh whole-branch review, then verified the full frontend suite before handoff.

**Continue:**

- Prove a claimed defect with a regression test before changing production code.

**Stop:**

- Trusting a review finding about data keys without first reading the parser that consumes the data.

## 2026-11-30 · Ad-hoc · gateway-density-compact-selector

<!-- scanned: #7ca099 -->

**Headline:** Fixed the display-settings Compact option by correcting a dead nested SCSS selector and adding a regression test.

**Went well:**

- Traced the no-op density control from the drawer through the stored class to the compiled SCSS selector before editing.

**Continue:**

- Confirm a verification gate that cannot run tests with a direct Vitest run in the gateway workspace before reporting done.

**Stop:**

- Accepting a nested CSS modifier selector when both classes are applied to the same element.

## 2026-11-30 · Plan 5 · gateway-app-card-restyle

<!-- scanned: #0b3b81 -->

**Headline:** Restyled the gateway service catalog card into a theme-adaptive editorial tile without changing its data or behavior.

**Went well:**

- Kept the restyle theme-safe by expressing every new color as a Bootstrap variable and proving it with a diff inspection.

**Continue:**

- Confirm key factual claims from a fresh reviewer with direct commands when the verification gate is unverifiable.

**Stop:**

- Style cross-component counts with a semantic class rather than data-cy test hooks.

## 2026-11-30 · Ad-hoc · gateway-card-remote-entries

<!-- scanned: #9ca9b9 -->

**Headline:** Fixed the gateway blog card kebab menu so it lists every remote entity the blog service exposes.

**Went well:**

- Traced the kebab-menu symptom through the federation loader to the hand-written landing links before editing.

**Continue:**

- Guard hand-written federation contracts with tests that compare them to generated entity definitions.

**Stop:**

- Trusting a verification gate that timed out without direct command checks.

## 2026-11-30 · Plan Ad-hoc · gateway-liquibase-id-collision

<!-- scanned: #026fb4 -->

**Headline:** Diagnosed and fixed a faker/seed primary-key collision that blocked gateway startup on a seeded database.

**Went well:**

- Verified the root causes with live process, container, and database command checks before editing.

**Continue:**

- Keep diagnosis claims grounded in command output from the worktree before publishing them.

**Stop:**

- Trusting an agent report whose verification timed out without direct command checks.

## 2026-11-30 · Plan 4 · gateway-service-catalog

<!-- scanned: #6ef581 -->

**Headline:** Built and verified a gateway service-catalog landing page across 12 tasks with generated entities, widgets, and federation menus.

**Went well:**

- Ran each of the 12 tasks through implement, review, and fix commits, then verified the whole branch before merging main.

**Continue:**

- Verify factual claims with direct commands in the worktree, including the committed lockfile and the layout opt-out, before pushing.

**Stop:**

- Raising a single test timeout when every test in the file pays the same setup cost.

## 2026-11-29 · Plan 3 · retro-lesson-pipeline

<!-- scanned: #426bcd -->

**Headline:** Replaced the plan-start retro ritual with a work-end lesson pipeline across six adapters and one consumer project.

**Went well:**

- Verified adapter byte-sync and installed-skill hashes mechanically before publishing.

**Continue:**

- Keep canonical prose byte-synced across every adapter and verify installed copies by hash.

**Stop:**

- Checking only a fixed file list for stale wording before publishing.

## 2026-11-29 · Plan 2 · session-worktree-isolation

<!-- scanned: #88d1c2 -->

**Headline:** Added one written session-isolation rule to root `AGENTS.md` via a dedicated branch and worktree.

**Went well:**

- Created the worktree and branch before the first write, then verified the diff was exactly one added line.

**Continue:**

- Apply the existing retro guidance before planning; keep documentation changes to the verified minimum.

**Stop:**

- Bundling extra machinery (hooks, plugins, per-service rules) into a docs-only request.

## 2026-11-29 · Plan 1 · root-readme

<!-- scanned: #36be2e -->

**Headline:** Added a factual root README with a practical dev-setup quickstart, verified against repo scripts and paths.

**Went well:**

- Gathered repo facts before drafting and verified key claims with command checks.

**Continue:**

- Ground documentation commands/ports in `package.json`, compose, and AGENTS facts before writing.

**Stop:**

- Making file changes directly on `main`; create a branch (and worktree when isolation is useful) before editing, even for small docs.

## Archived lessons

<!-- Evicted lessons with their counts and first-seen dates. -->

### browser-facing-oidc-endpoints-use-the-public-host

- **Statement:** Point the browser-facing OIDC authorization URI at the host the browser can reach, and keep discovery, token and JWKS on the internal service name.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `docker-compose/README-DOCKER-COMPOSE.md`
- **Sources:** 2026-12-09 · Ad-hoc · expired-session-redirect-host · Continue · `#628b5a` (open) · 2026-12-09 · Ad-hoc · expired-session-redirect-host · Stop · `#7174b6` (open)
- **Meta:** first_seen 2026-12-09 · implementation_ref — · notes evicted at the 2026-12-12 site-footer analysis under the five-active-slot cap (count 1 tie, earliest first_seen, lexicographic slug); the URI override itself shipped in the expired-session redirect change · links: 2 open, 0 materialized

### single-app-jdl-generates-into-its-own-directory

- **Statement:** Keep a single-application JDL inside the app directory it targets, because the generator uses the JDL file's directory as the destination root.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-03 · Plan 8 · orders-microservice · Stop · `#200ce5` (open)
- **Meta:** first_seen 2026-12-03 · implementation_ref — · notes new from the orders scaffold; evicted at the 2026-12-09 expired-session-redirect-host analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### internal-app-card-links-come-from-the-remote

- **Statement:** Read an internal app card's menu from the remote's `landing-menu-links` payload, and treat an empty list as legitimate when the service has no gateway-reachable route.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `.opencode/skills/jhipster-create-microservice/references/gotchas.md`
- **Sources:** 2026-12-06 · Ad-hoc · payments-landing-menu-drift · Continue · `#c11b52` (open)
- **Meta:** first_seen 2026-12-06 · implementation_ref — · notes new from the payments card fix; evicted at the 2026-12-09 expired-session-redirect-host analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### prove-durability-with-recreate-probe

- **Statement:** Prove a data-persistence fix with a create, recreate, verify-survival and clean-up probe instead of trusting the volume config.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Went well · `#d9ba74` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes evicted at the dev-session-timeout analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### verify-reviewer-findings-against-code

- **Statement:** Check each reviewer finding against the actual code or files before applying the fix.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Continue · `#a1efe6` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes evicted at the dev-session-timeout analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### keep-all-adapter-copies-byte-synced

- **Statement:** Keep canonical ritual prose byte-synced across every adapter and verify the installed copy is byte-identical before publishing.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 3 · Continue · `#e88365` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 5 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### apply-retro-guidance-before-planning

- **Statement:** Apply the existing retrospective guidance before planning, and hold documentation changes to the verified minimum.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Continue · `#af509b` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 4 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### keep-docs-requests-to-their-own-scope

- **Statement:** Keep a docs-only request inside its own scope instead of bundling hooks, plugins, or per-service rules into it.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 2 · Stop · `#05d16a` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the Plan 4 analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### ground-docs-in-repo-facts

- **Statement:** Ground documentation commands, ports, and paths in the repo's package manifest, compose files, and agent facts before writing them.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-29 · Plan 1 · Continue · `#391e0d` (open)
- **Meta:** first_seen 2026-11-29 · implementation_ref — · notes evicted at the gateway-card analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### style-cross-component-counts-with-semantic-classes

- **Statement:** Style another component's internals through semantic classes rather than data-cy test hooks.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 5 · gateway-app-card-restyle · Stop · `#d89551` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the gateway-density analysis under the five-active-slot cap (count 1 tie, earliest standing) · links: 1 open, 0 materialized

### suite-level-timeout-for-shared-setup

- **Statement:** Raise the timeout for a whole test suite when every test in the file pays the same setup cost, instead of patching one test at a time.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Plan 4 · Stop · `#9cb231` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-02 keycloak-persist-data analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### keep-teardown-consistent-with-persistent-data

- **Statement:** When you make service data persistent, keep routine teardown non-destructive and expose a separate reset that removes volumes.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-02 · Ad-hoc · keycloak-persist-data · Stop · `#599219` (open)
- **Meta:** first_seen 2026-12-02 · implementation_ref — · notes evicted at the 2026-12-06 payments-landing-menu-drift analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 1 open, 0 materialized

### permit-mfe-build-assets-and-401-xhr-paths

- **Statement:** Permit the microfrontend build-asset paths the federation manifest actually serves, and answer XHR paths with 401 instead of an IdP redirect.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `gateway/AGENTS.md`
- **Sources:** 2026-12-09 · Ad-hoc · expired-session-redirect-host · Continue · `#163085` (open) · 2026-12-09 · Ad-hoc · expired-session-redirect-host · Stop · `#da271c` (open)
- **Meta:** first_seen 2026-12-09 · implementation_ref — · notes new from the expired-session redirect fix; Vite emits remote chunks under `/services/<svc>/assets/**` and only `/api/**` mapped to 401, so expired chunk and API fetches followed the IdP redirect; target proposed, not implemented; evicted at the 2026-12-14 mfg-foundation-followups analysis under the five-active-slot cap (count 1 tie, earliest first_seen) · links: 2 open, 0 materialized

### keep-ci-thin-and-essential-for-the-phase

- **Statement:** When adding CI or automation, make workflows thin callers of existing repo scripts, remove duplicate command definitions before adding new ones, and keep only the essential gates for the project's current phase.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root) — CI and automation rule
- **Sources:** 2026-12-20 · Plan 15 · docs-agentic-sdlc-module-0 · Continue · `#c27bf8` (open) · 2026-12-20 · Plan 15 · docs-agentic-sdlc-module-0 · Continue · `#2fed6b` (open) · 2026-12-20 · Plan 15 · docs-agentic-sdlc-module-0 · Stop · `#e6d5eb` (open)
- **Meta:** first_seen 2026-12-20 · implementation_ref — · notes new from the Module 0 branch: the first spec environment prescribed broad M4 CI gates (Sonar, dependency/secret scans, e2e, SBOM) before the owner's review set a minimal-CI, no-duplication direction; the corrected spec, ADR and baseline now require thin callers of existing scripts, a minimal security scan and deferral of non-essential gates; the resume-exhausted-subagent-with-plan candidate was evicted under the five-active-slot cap (count 1 tie, lexicographic slug); declined at owner review on PR #33 — one-off architecture-stage decision already recorded in the spec/ADR, not failure-derived; do not revive unless the owner explicitly reopens it · links: 3 open, 0 materialized

### update-seeded-row-preserve-lists-with-each-seed

- **Statement:** When a new seeded service or entity is added, update every test cleanup allowlist that preserves seeded rows, or derive the preserved keys from the seed source.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `gateway/AGENTS.md` — Liquibase gotchas
- **Sources:** 2026-12-20 · Plan 13 · feat-mfg-consumer-core · Continue · `#df5101` (open) · 2026-12-20 · Plan 13 · feat-mfg-consumer-core · Stop · `#e5ff18` (open)
- **Meta:** first_seen 2026-12-20 · implementation_ref — · notes new from branch-end verification: the seeded mfg AppCard predates this branch, but AppCardResourceIT's SEEDED_SERVICE_KEYS preserve list still named only blog, store, orders and payments, so its @AfterEach cleanup deleted the mfg seed whenever it ran before AppCardTargetUrlChangelogIT; the permit-mfe-build-assets-and-401-xhr-paths duplicate was dropped from the standing list (already archived) to free the fifth slot; evicted at the 2026-12-21 docs-agentic-sdlc-module-3 analysis under the five-active-slot cap after resume-exhausted-subagent-with-plan returned to the active list (lowest-count candidate, count 1) · links: 2 open, 0 materialized

### restore-exact-destination-and-scope-after-external-redirect

- **Statement:** Restore the exact page, query and service scope a user left before an external sign-in, and test the round trip.
- **Count:** 2 / threshold 2
- **Status:** archived
- **Target:** `gateway/AGENTS.md`
- **Sources:** 2026-12-12 · Plan 10 · site-footer · Went well · `#c76890` (open) · 2026-12-12 · Plan 10 · site-footer · Continue · `#b62057` (open) · 2026-12-13 · Plan 11 · mfg-foundation · Went well · `#6ce873` (open)
- **Meta:** first_seen 2026-12-12 · implementation_ref — · notes new from the site-footer round-trip fixes: five separate commits repaired path, query and service-scope restoration across sign-out/sign-in, so the rule is recorded before it recurs; matched at the 2026-12-13 mfg-foundation analysis, where the sign-in redirect was ported from the reference app instead of rediscovered; deferred 2026-12-14 · owner decision at the mfg-foundation batch, re-listed at the next branch end; evicted at the 2026-12-21 fix/mfg-khobar-nearby-toggle analysis under the five-active-slot cap (count 2 tie, earliest first_seen, lexicographic slug) · links: 3 open, 0 materialized

### hide-empty-section-controls

- **Statement:** Hide or disable a UI control when the section it drives would render nothing, instead of leaving it clickable with no effect.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle · Stop · `#929337` (open)
- **Meta:** first_seen 2026-12-21 · implementation_ref — · notes new from the mfg Khobar nearby fix: the Cards/Map toggle stayed visible and persisted the chosen view while an empty nearby list rendered nothing, so the control looked active with no effect; evicted at the 2026-12-22 docs-harness-teaching-mode analysis under the five-active-slot cap (lowest-count candidate, count 1) · links: 1 open, 0 materialized

### trace-no-op-ui-settings-to-compiled-styles

- **Statement:** Trace a no-op UI setting through state, rendered classes, and compiled styles before editing.
- **Count:** 2 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Went well · `#c575b7` (open) · 2026-11-30 · Ad-hoc · gateway-density-compact-selector · Stop · `#f562e0` (open) · 2026-12-21 · Ad-hoc · fix-mfg-khobar-nearby-toggle · Went well · `#36c452` (open)
- **Meta:** first_seen 2026-11-30 · implementation_ref — · notes evicted at the 2026-12-03 orders-microservice analysis under the five-active-slot cap (count 1 tie, earliest first_seen); revived at the 2026-12-21 fix/mfg-khobar-nearby-toggle analysis where a dead Cards/Map toggle was traced through state, render guard, CSS and Khobar seed data before editing; ready 2026-12-21 · fix/mfg-khobar-nearby-toggle; deferred 2026-12-21 · owner decision at the fix/mfg-khobar-nearby-toggle branch-end batch, re-listed at the next branch end; evicted at the 2026-12-25 feat-sdlc-project-sync analysis under the five-active-slot cap (lowest-count deferred, count 2, earliest first_seen) · links: 3 open, 0 materialized
### check-checker-glob-before-formatting

- **Statement:** Check a checker's configured file globs before treating an out-of-scope file as a failure to fix.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root)
- **Sources:** 2026-12-25 · Ad-hoc · fix-budget-gate-options · Continue · `#535f90` (open)
- **Meta:** first_seen 2026-12-25 · implementation_ref — · notes new from the fix-budget-gate-options branch: repo `prettier:check` only matches `*.{md,json,yml,js,cjs,mjs,ts,cts,mts}`, so formatting the already-dirty mockup HTML with Prettier produced a 649-line reflow for a file the script never checks; the mockup was restored to HEAD instead; evicted at the 2026-12-28 feat-mfg-plan-5 analysis under the five-active-slot cap (count 1 tie, earliest first_seen 2026-12-25, lexicographic slug) · links: 1 open, 0 materialized

### route-plan-task-project-items-by-scope

- **Statement:** Route plan-task project items by task scope — app projects only for app-only tasks, umbrella only for cross-cutting — instead of reusing slice targets.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `docs/agentic-sdlc/projects.md`
- **Sources:** 2026-12-25 · Plan 30 · feat-sdlc-project-sync · Continue · `#fd2be3` (open)
- **Meta:** first_seen 2026-12-25 · implementation_ref — · notes new from the SDLC project sync branch: plan task sub-issues initially reused slice targets and attached the umbrella to app-only tasks; the fix added resolveTaskTargets so app-only scopes target app projects only; evicted at the 2026-12-28 feat-mfg-plan-5 analysis under the five-active-slot cap (count 1 tie, earliest first_seen 2026-12-25) · links: 1 open, 0 materialized

### mirror-spring-config-block-in-test-profile

- **Statement:** When adding a Spring configuration block to an app's main `application.yml`, mirror it in the app's test-profile `application.yml` in the same change.
- **Count:** 1 / threshold 2
- **Status:** archived
- **Target:** `AGENTS.md` (repo root) — Build & test prerequisites
- **Sources:** 2026-12-28 · Plan 31 · feat-mfg-plan-5 · Continue · `#43157c` (open)
- **Meta:** first_seen 2026-12-28 · implementation_ref — · notes new from the feat-mfg-plan-5 branch: the new `mfg.metering` feature block was missing from `mfg/src/test/resources/config/application.yml`, whose test profile is standalone, so the fail-fast `MeteringProperties` constructor broke mfg CI tests until the block was copied in commit 8f04d17; target proposed for the root Build & test prerequisites section; evicted at the 2027-01-02 feat-mfg-real-live-offers analysis under the five-active-slot cap (lowest-count candidate, count 1) · links: 1 open, 0 materialized
