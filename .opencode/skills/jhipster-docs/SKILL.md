---
name: jhipster-docs
description: Use when a JHipster question needs documentation lookup, version facts, or a decision on whether to search the web. Covers JDL, entities, microservices, and version-specific behaviour in any JHipster project.
---

# JHipster knowledge lookup

## Overview

Answer JHipster questions from the cheapest authoritative source first: the
repo, then distilled skills, then a curated doc map, and only then web search.

## When to use

- A JHipster version fact, config value, command, or port is in question.
- You need a specific jhipster.tech page (JDL, entities, microservices).
- You are deciding whether a web search is even needed.

When not to use: debugging this project's own application code, build failures,
or runtime errors — use the repo's normal engineering workflow.

## The lookup ladder

Follow this ladder in order. Stop at the first tier that answers the question.

### Tier 1 — Repo first (never search)

Version, commands, ports, config, test runners: read local files —
`jhipsterVersion` in an app's `.yo-rc.json`, `package.json`, `AGENTS.md` /
`CLAUDE.md`, `.jhipster/`. If this repo ships its own conventions skill, load it
and apply it. Repo facts always win over web facts, so read `jhipsterVersion`
before consulting jhipster.tech.

### Tier 2 — Distilled skill knowledge

If a distilled workflow skill answers the question, load it instead of
re-deriving: `jhipster-create-microservice`, `jhipster-add-entity` carry the
common workflows and pitfalls.

### Tier 3 — Fetch a known doc page

For a detail not covered above (e.g. exact JDL syntax for one option), fetch
the mapped URL from [references/doc-map.md](references/doc-map.md) directly —
deterministic, one hop, no search-engine noise. JDL sub-topics (entities &
fields, relationships, options, deployments) are linked from the JDL intro
page's nav; follow links from there rather than guessing URLs.

### Tier 4 — Web search, last resort

Only for topics outside the doc map: new releases, changelogs, bug reports.
