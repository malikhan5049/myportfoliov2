#!/usr/bin/env node
// Checks formatting only for files changed by a PR, using the repo's existing
// Prettier dependency. Avoids the pre-existing AGENTS.md root-check debt and
// keeps docs changes checked without formatting unrelated legacy docs.
//
// Usage: node scripts/ci/verify-changed-format.mjs <base-sha> <head-sha>

import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { extname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const FORMAT_EXTENSIONS = new Set(['.md', '.json', '.yml', '.yaml', '.js', '.mjs', '.cjs', '.ts', '.cts', '.mts', '.tsx']);

// Append-only retrospective logs contain historical entries that must not be
// reformatted (retrospective entries are immutable); they are excluded from the
// changed-file format gate until a dedicated policy exists.
export const SKIPPED_LOG_FILES = new Set(['docs/superpowers/retrospectives.md', 'docs/superpowers/retrospectives-archive.md']);

export function filterFormatFiles(files, fileExists = existsSync) {
  return files
    .map(file => file.replaceAll('\\', '/').trim())
    .filter(Boolean)
    .filter(file => !SKIPPED_LOG_FILES.has(file))
    .filter(file => FORMAT_EXTENSIONS.has(extname(file).toLowerCase()))
    .filter(file => fileExists(file));
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [base, head] = process.argv.slice(2);
  if (!base || !head) {
    console.error('FAIL usage: node scripts/ci/verify-changed-format.mjs <base-sha> <head-sha>');
    process.exit(2);
  }
  const diffOutput = execFileSync('git', ['diff', '--name-only', `${base}...${head}`], {
    encoding: 'utf8',
  });
  const files = filterFormatFiles(diffOutput.split(/\r?\n/));
  if (files.length === 0) {
    console.log('NO_CHANGED_FORMAT_FILES');
    process.exit(0);
  }
  const npx = process.platform === 'win32' ? 'npx.cmd' : 'npx';
  const result = spawnSync(npx, ['--no-install', 'prettier', '--check', ...files], {
    stdio: 'inherit',
  });
  process.exit(result.status ?? 1);
}
