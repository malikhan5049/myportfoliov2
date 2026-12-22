# Blog App Card Cover Artwork Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the seeded Blog app card cover with a blog-journal themed 480×160 static SVG at the existing asset path, guarded by a Vitest asset test, with no database, API, module-federation or i18n changes.

**Architecture:** `gateway/src/main/webapp/content/images/landing-blog-cover.svg` is already the seeded `cover_image_url` for the Blog AppCard row and is copied by Vite to `content/images` at build time. `app-card.tsx` renders `card.coverImageUrl || DEFAULT_COVER_SRC`; replacing the SVG contents updates the rendered cover without touching rows, changelogs or federation wiring.

**Tech Stack:** Hand-authored SVG, Vite static asset copy, Vitest (happy-dom), GitHub Actions CI.

**Spec:** `docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md`

## Global Constraints

- Keep the asset path exactly `gateway/src/main/webapp/content/images/landing-blog-cover.svg` (URL `/content/images/landing-blog-cover.svg`); do not rename it.
- Root SVG contract: `xmlns="http://www.w3.org/2000/svg"`, `viewBox="0 0 480 160"`, `role="img"`, `aria-hidden="true"`, `focusable="false"`, `data-artwork="blog-journal"`.
- Hand-authored SVG only: no scripts, external references, embedded raster data, text, secrets or Issue text.
- Do not edit Liquibase changelogs, `master.xml`, `reactive-mf.jdl`, generated layers, module-federation config, i18n bundles, other covers, upload validation or `AGENTS.md`.
- No new dependencies; feature branch/worktree and PR only; owner merges; branch-end retrospective runs before the PR opens.

## Review Focus

1. Blog card rows with an admin-uploaded data-URL cover must keep rendering the uploaded image, not the seeded SVG — pinned by existing `app-card.spec.tsx` cover/upload tests.
2. Blog or other cards with null/empty `coverImageUrl` must keep the `landing-default-cover.svg` fallback — pinned by existing `app-card.spec.tsx` fallback assertions and `app-card.tsx` `|| DEFAULT_COVER_SRC`.
3. Compact landing layout cover height must remain `9.5rem` so the 3:1 artwork does not distort the card — pinned by `app-card.density.spec.ts`.
4. Vite production build must copy the updated `content/images/landing-blog-cover.svg` into the build output — verified by `npm run build --workspace gateway` plus owner landing-page smoke.
5. Admin cover upload must keep rejecting SVG file types while seeded SVG defaults stay served statically — pinned by existing `cover-upload.spec.ts` in the gateway webapp suite.

---

### Task 1: Record the design documents

**Files:**

- Create: `docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md`
- Create: `docs/adr/0002-blog-app-card-cover-in-place-svg.md`
- Create: `docs/superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md`
- Modify: `docs/adr/README.md` (add index row `0002`)

**Interfaces:**

- Consumes: owner design sign-off on Issue #46.
- Produces: spec/ADR/plan documents cited by Task 2 and the PR.

- [ ] **Step 1: Confirm the spec, ADR-0002 and plan files contain the approved design**

Paths: `docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md`, `docs/adr/0002-blog-app-card-cover-in-place-svg.md`, `docs/superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md`; ADR index row `0002` in `docs/adr/README.md` with status `Proposed`.

- [ ] **Step 2: Check formatting and links**

Run: `npx prettier --check docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md docs/adr/0002-blog-app-card-cover-in-place-svg.md docs/adr/README.md docs/superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md`
Expected: exit 0, all matched files use Prettier code style.

- [ ] **Step 3: Commit**

```bash
git add docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md docs/adr/0002-blog-app-card-cover-in-place-svg.md docs/adr/README.md docs/superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md
git commit -m "docs(adr): record blog app card cover artwork design"
```

---

### Task 2: Replace Blog cover artwork behind a Vitest guard

**Files:**

- Create: `gateway/src/test/javascript/app/landing-blog-cover.spec.ts`
- Modify: `gateway/src/main/webapp/content/images/landing-blog-cover.svg`

**Interfaces:**

- Consumes: nothing from earlier tasks.
- Produces: seeded asset contract (`data-artwork="blog-journal"`, 480×160 viewBox, gradient id, ARIA attrs) consumed by Task 3 verification and the owner visual check.

- [ ] **Step 1: Write the failing test**

Create `gateway/src/test/javascript/app/landing-blog-cover.spec.ts`:

```ts
import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

const candidates = [
  'src/main/webapp/content/images/landing-blog-cover.svg',
  'gateway/src/main/webapp/content/images/landing-blog-cover.svg',
  'content/images/landing-blog-cover.svg',
];
const coverPath = candidates.map(candidate => path.resolve(process.cwd(), candidate)).find(existsSync);
const coverSvg = coverPath ? readFileSync(coverPath, 'utf8') : '';

describe('landing blog cover artwork', () => {
  it('ships the blog-journal 480x160 decorative SVG at the seeded asset path', () => {
    expect(coverPath).toBeDefined();
    expect(coverSvg).toMatch(/^<svg[^>]*viewBox="0 0 480 160"/);
    expect(coverSvg).toContain('role="img"');
    expect(coverSvg).toContain('aria-hidden="true"');
    expect(coverSvg).toContain('focusable="false"');
    expect(coverSvg).toContain('id="landingBlogCoverGradient"');
    expect(coverSvg).toContain('data-artwork="blog-journal"');
    expect(coverSvg).not.toContain('landingDefaultCoverGradient');
  });
});
```

- [ ] **Step 2: Run the test to verify RED**

Run: `npm run webapp:test --workspace gateway`
Expected: FAIL in `landing-blog-cover.spec.ts` on missing `data-artwork="blog-journal"` (existing asset lacks the marker); all other existing suites pass.

- [ ] **Step 3: Replace `gateway/src/main/webapp/content/images/landing-blog-cover.svg`**

Write the approved blog-journal artwork:

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 480 160" role="img" aria-hidden="true" focusable="false" data-artwork="blog-journal">
  <defs>
    <linearGradient id="landingBlogCoverGradient" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#0d6efd" stop-opacity="0.28" />
      <stop offset="1" stop-color="#6ea8fe" stop-opacity="0.10" />
    </linearGradient>
  </defs>
  <rect width="480" height="160" fill="url(#landingBlogCoverGradient)" />
  <g fill="#ffffff" fill-opacity="0.55">
    <rect x="62" y="90" width="58" height="24" rx="12" />
    <rect x="128" y="34" width="112" height="92" rx="10" />
    <rect x="240" y="34" width="112" height="92" rx="10" />
    <rect x="360" y="44" width="58" height="24" rx="12" />
  </g>
  <path d="M240 44 V116" fill="none" stroke="#0d6efd" stroke-opacity="0.45" stroke-width="6" stroke-linecap="round" />
  <g fill="#0d6efd" fill-opacity="0.45">
    <rect x="146" y="56" width="76" height="8" rx="4" />
    <rect x="146" y="74" width="60" height="8" rx="4" />
    <rect x="146" y="92" width="70" height="8" rx="4" />
    <rect x="258" y="56" width="76" height="8" rx="4" />
    <rect x="258" y="74" width="54" height="8" rx="4" />
    <rect x="258" y="92" width="68" height="8" rx="4" />
    <circle cx="74" cy="102" r="4" />
    <circle cx="372" cy="56" r="4" />
  </g>
</svg>
```

- [ ] **Step 4: Run the test to verify GREEN**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS, all gateway Vitest suites green including `landing-blog-cover.spec.ts`.

- [ ] **Step 5: Check formatting and commit**

Run: `npx prettier --check gateway/src/test/javascript/app/landing-blog-cover.spec.ts && git diff --check`
Expected: exit 0, no whitespace errors.

```bash
git add gateway/src/main/webapp/content/images/landing-blog-cover.svg gateway/src/test/javascript/app/landing-blog-cover.spec.ts
git commit -m "feat(gateway): replace blog app card cover artwork"
```

---

### Task 3: Whole-branch verification and PR handoff

**Files:**

- Verify only; no source edits expected.

**Interfaces:**

- Consumes: Task 1 docs and Task 2 asset/test.
- Produces: verification evidence, PR, review record and branch-end retrospective.

- [ ] **Step 1: Run all required branch checks**

Run:
`npm run webapp:test --workspace gateway`
`npm run backend:unit:test --workspace gateway` (Docker/Testcontainers required)
`npm run build --workspace gateway`
`npx prettier --check gateway/src/test/javascript/app/landing-blog-cover.spec.ts docs/superpowers/specs/2026-12-21-blog-app-card-cover-artwork.md docs/adr/0002-blog-app-card-cover-in-place-svg.md docs/adr/README.md docs/superpowers/plans/2026-12-21-blog-app-card-cover-artwork.md`
`node scripts/ci/verify-changed-format.mjs <base> HEAD`
`node scripts/security-scan.mjs <base> HEAD`
`git diff --check`
`git diff --name-only <base>..HEAD`

Expected: webapp suite PASS; gateway backend suite PASS (including `AppCardSeedIT`/`AppCardCoverChangelogIT`); build PASS; Prettier PASS; changed format PASS; `SECRET_SCAN_OK`; no whitespace errors; changed files limited to the docs, ADR index, SVG and new test spec (no Liquibase/master.xml/i18n/federation/AGENTS changes).

- [ ] **Step 2: Run branch-end retrospective and open PR**

Record the branch-end retro entry/archive rotation per `.opencode/skills/plan-retrospectives/SKILL.md` in its own commit; push branch and open PR with `.github/PULL_REQUEST_TEMPLATE.md` linking Issue #46 → spec → ADR-0002 → plan, actual verification output, rollback and owner-gate notes. Owner visual check of the rendered Blog card is requested in the PR.

- [ ] **Step 3: Independent review and owner merge**

Dispatch a fresh read-only reviewer session per `.opencode/skills/sdlc-review/SKILL.md` with diff, Issue/spec/ADR/plan and test evidence; fix Critical/Important findings test-first; verify CI green; owner records merge approval and merges. No deploy/release action.
