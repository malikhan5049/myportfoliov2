#!/usr/bin/env node
// Fails a PR check when the PR leaves open issues it is tied to without a
// closing keyword in the PR description. Catches PRs that fold follow-up
// issues into a branch but forget `Closes #N` in the body.
//
// Exported pure helpers are unit-tested in scripts/ci/scripts.test.mjs.

import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ISSUE_REF_PATTERN = String.raw`(?:#(\d+)|https?:\/\/github\.com\/[^/\s]+\/[^/\s]+\/issues\/(\d+))`;
const CLOSING_KEYWORDS = 'closes|closed|close|fixes|fixed|fix|resolves|resolved|resolve';
const NON_CLOSING_KEYWORDS = 'references|reference|refs|ref|related(?:\\s+to)?|see';

function collectRefs(body, pattern) {
  const issues = new Set();
  for (const match of String(body ?? '').matchAll(pattern)) {
    issues.add(Number(match[1] ?? match[2]));
  }
  return issues;
}

function stripInlineCode(line) {
  let result = '';
  let index = 0;
  while (index < line.length) {
    if (line[index] !== '`') {
      result += line[index];
      index += 1;
      continue;
    }
    let run = 0;
    while (line[index + run] === '`') run += 1;
    let cursor = index + run;
    let close = -1;
    while (cursor < line.length) {
      if (line[cursor] === '`') {
        let closeRun = 0;
        while (line[cursor + closeRun] === '`') closeRun += 1;
        if (closeRun === run) {
          close = cursor;
          break;
        }
        cursor += closeRun;
      } else {
        cursor += 1;
      }
    }
    if (close === -1) {
      result += line.slice(index, index + run);
      index += run;
    } else {
      result += ' ';
      index = close + run;
    }
  }
  return result;
}

// GitHub ignores issue references and closing keywords inside fenced code
// blocks and inline code spans, so strip them before parsing.
export function stripCodeFormatting(markdown) {
  const lines = String(markdown ?? '').split('\n');
  const output = [];
  let fence = null;
  for (const line of lines) {
    if (fence) {
      const closing = line.match(/^[ \t]*(`{3,}|~{3,})[ \t]*$/);
      if (closing && closing[1][0] === fence.char && closing[1].length >= fence.length) {
        fence = null;
      }
      output.push('');
      continue;
    }
    const opening = line.match(/^[ \t]*(`{3,}|~{3,})/);
    if (opening) {
      fence = { char: opening[1][0], length: opening[1].length };
      output.push('');
      continue;
    }
    output.push(stripInlineCode(line));
  }
  return output.join('\n');
}

export function parseClosingIssues(body) {
  return collectRefs(stripCodeFormatting(body), new RegExp(String.raw`\b(?:${CLOSING_KEYWORDS})\b\s*:?\s*${ISSUE_REF_PATTERN}`, 'gi'));
}

export function parseReferencedIssues(body) {
  return collectRefs(stripCodeFormatting(body), new RegExp(ISSUE_REF_PATTERN, 'gi'));
}

export function parseNonClosingRefs(body) {
  return collectRefs(stripCodeFormatting(body), new RegExp(String.raw`\b(?:${NON_CLOSING_KEYWORDS})\b\s*:?\s*${ISSUE_REF_PATTERN}`, 'gi'));
}

export function findUnclosedReferencedIssues({ body, openIssueNumbers = [], crossReferencedOpenIssues = [] }) {
  const closing = parseClosingIssues(body);
  const nonClosing = parseNonClosingRefs(body);
  const open = new Set(openIssueNumbers);
  const candidates = new Set();
  for (const number of parseReferencedIssues(body)) {
    if (open.has(number)) candidates.add(number);
  }
  for (const number of crossReferencedOpenIssues) {
    candidates.add(number);
  }
  for (const number of closing) candidates.delete(number);
  for (const number of nonClosing) candidates.delete(number);
  return [...candidates].sort((a, b) => a - b);
}

export function filterCrossReferencedOpenIssues(timelineEvents) {
  const numbers = new Set();
  for (const event of Array.isArray(timelineEvents) ? timelineEvents : []) {
    if (event?.event !== 'cross-referenced') continue;
    const issue = event.source?.issue;
    if (!issue || issue.pull_request) continue;
    if (issue.state !== 'open') continue;
    if (!Number.isInteger(issue.number)) continue;
    numbers.add(issue.number);
  }
  return [...numbers].sort((a, b) => a - b);
}

function githubGet(url, token) {
  return fetch(url, {
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: 'application/vnd.github+json',
      'X-GitHub-Api-Version': '2022-11-28',
    },
  });
}

async function fetchOpenIssueNumbers(repo, token, numbers) {
  const open = [];
  for (const number of numbers) {
    const response = await githubGet(`https://api.github.com/repos/${repo}/issues/${number}`, token);
    if (response.status === 404) continue;
    if (!response.ok) {
      throw new Error(`GitHub API ${response.status} fetching issue #${number}`);
    }
    const issue = await response.json();
    if (issue?.pull_request) continue;
    if (issue?.state !== 'open') continue;
    open.push(number);
  }
  return open;
}

async function fetchTimeline(repo, token, prNumber) {
  const events = [];
  for (let page = 1; ; page += 1) {
    const response = await githubGet(`https://api.github.com/repos/${repo}/issues/${prNumber}/timeline?per_page=100&page=${page}`, token);
    if (!response.ok) {
      throw new Error(`GitHub API ${response.status} fetching PR #${prNumber} timeline`);
    }
    const batch = await response.json();
    if (!Array.isArray(batch)) break;
    events.push(...batch);
    if (batch.length < 100) break;
  }
  return events;
}

async function main() {
  const eventPath = process.env.GITHUB_EVENT_PATH;
  const repo = process.env.GITHUB_REPOSITORY;
  const token = process.env.GITHUB_TOKEN;
  if (!eventPath || !repo || !token) {
    console.error('FAIL missing GITHUB_EVENT_PATH, GITHUB_REPOSITORY or GITHUB_TOKEN');
    process.exit(2);
  }

  let event;
  try {
    event = JSON.parse(readFileSync(eventPath, 'utf8'));
  } catch (error) {
    console.error(`FAIL could not read event payload: ${error.message}`);
    process.exit(2);
  }

  const pr = event.pull_request;
  const prNumber = pr?.number ?? event.number;
  if (!prNumber) {
    console.error('FAIL event payload has no pull_request number');
    process.exit(2);
  }
  const body = pr?.body ?? '';

  let openIssueNumbers;
  let crossReferencedOpenIssues;
  try {
    const referenced = [...parseReferencedIssues(body)].sort((a, b) => a - b);
    openIssueNumbers = await fetchOpenIssueNumbers(repo, token, referenced);
    const timeline = await fetchTimeline(repo, token, prNumber);
    crossReferencedOpenIssues = filterCrossReferencedOpenIssues(timeline);
  } catch (error) {
    console.error(`FAIL ${error.message}`);
    process.exit(1);
  }

  const violations = findUnclosedReferencedIssues({ body, openIssueNumbers, crossReferencedOpenIssues });
  if (violations.length > 0) {
    console.error(`FAIL PR #${prNumber} references open issue(s) without a closing keyword: ${violations.map(n => `#${n}`).join(', ')}`);
    console.error(
      'Add plain-text Closes #N (outside backticks/code formatting) for every issue this PR fixes (including folded follow-ups), or mark intentional non-closing references with Refs #N.',
    );
    process.exit(1);
  }
  console.log('PR_CLOSING_OK');
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch(error => {
    console.error(`FAIL ${error.message}`);
    process.exit(1);
  });
}
