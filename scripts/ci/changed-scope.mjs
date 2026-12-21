#!/usr/bin/env node
// Determines which application workspaces a PR touches so CI runs the smallest
// required test matrix. Emits GitHub Actions outputs:
//   apps=["gateway","payments"]
//   has_apps=true
//
// Usage: node scripts/ci/changed-scope.mjs <base-sha> <head-sha>
// Exported classifyChangedFiles() is unit-tested in changed-scope.test.mjs.

import { execFileSync } from 'node:child_process';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const APPS = ['gateway', 'blog', 'store', 'orders', 'payments', 'mfg'];
const GLOBAL_DEPENDENCY_FILES = new Set(['package-lock.json']);

export function packageJsonNeedsAllApps(baseText, headText) {
  const normalized = text => {
    try {
      const manifest = JSON.parse(text);
      delete manifest.scripts;
      return JSON.stringify(manifest);
    } catch {
      return null;
    }
  };
  const base = normalized(baseText);
  const head = normalized(headText);
  return base === null || head === null || base !== head;
}

export function classifyChangedFiles(files, { packageJsonNeedsAll = false } = {}) {
  const apps = new Set();
  for (const raw of files) {
    const file = raw.replaceAll('\\', '/');
    if (GLOBAL_DEPENDENCY_FILES.has(file) || (file === 'package.json' && packageJsonNeedsAll)) {
      for (const app of APPS) {
        apps.add(app);
      }
      continue;
    }
    // Markdown files in an app directory are documentation, not app changes.
    if (file.toLowerCase().endsWith('.md')) {
      continue;
    }
    const app = APPS.find(candidate => file === candidate || file.startsWith(`${candidate}/`));
    if (app) {
      apps.add(app);
    }
  }
  return APPS.filter(app => apps.has(app));
}

function gitShow(ref, path) {
  try {
    return execFileSync('git', ['show', `${ref}:${path}`], { encoding: 'utf8' });
  } catch {
    return null;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [base, head] = process.argv.slice(2);
  if (!base || !head) {
    console.error('FAIL usage: node scripts/ci/changed-scope.mjs <base-sha> <head-sha>');
    process.exit(2);
  }
  const output = execFileSync('git', ['diff', '--numstat', `${base}...${head}`], {
    encoding: 'utf8',
  });
  const files = output
    .split(/\r?\n/)
    .map(line => line.trim())
    .filter(Boolean)
    .filter(line => {
      const [added, deleted] = line.split('\t');
      return !(added === '0' && deleted === '0'); // ignore mode-only changes
    })
    .map(line => line.split('\t').slice(2).join('\t').split(' => ').pop());
  const packageJsonNeedsAll =
    files.includes('package.json') && packageJsonNeedsAllApps(gitShow(base, 'package.json') ?? '', gitShow(head, 'package.json') ?? '');
  const apps = classifyChangedFiles(files, { packageJsonNeedsAll });
  console.log(`apps=${JSON.stringify(apps)}`);
  console.log(`has_apps=${apps.length > 0}`);
}
