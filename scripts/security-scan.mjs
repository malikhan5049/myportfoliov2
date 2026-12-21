#!/usr/bin/env node
// Minimal deterministic secret scan. High-confidence credential patterns only;
// never prints the matched value, only pattern name, file and line.
//
// Usage (full tracked tree): node scripts/security-scan.mjs
// Usage (changed files):     node scripts/security-scan.mjs <base-sha> <head-sha>

import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const SECRET_PATTERNS = [
  { name: 'private-key', regex: /-----BEGIN (?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----/ },
  { name: 'aws-access-key', regex: /\bAKIA[0-9A-Z]{16}\b/ },
  { name: 'github-token', regex: /\bgh[pousr]_[A-Za-z0-9]{30,}\b/ },
  { name: 'slack-token', regex: /\bxox[baprs]-[A-Za-z0-9-]{10,}\b/ },
  { name: 'stripe-live-key', regex: /\bsk_live_[A-Za-z0-9]{16,}\b/ },
  { name: 'google-api-key', regex: /\bAIza[0-9A-Za-z_-]{35}\b/ },
];

const SKIPPED_PREFIXES = ['.git/', 'node_modules/', 'dist/', 'build/', 'coverage/', '.gradle/'];
const SKIPPED_FILES = new Set(['package-lock.json']);

export function scanText(text) {
  const findings = [];
  const lines = text.split(/\r?\n/);
  lines.forEach((line, index) => {
    for (const pattern of SECRET_PATTERNS) {
      if (pattern.regex.test(line)) {
        findings.push({ line: index + 1, pattern: pattern.name });
      }
    }
  });
  return findings;
}

function scanFile(file) {
  try {
    const full = resolve(process.cwd(), file);
    if (!existsSync(full) || !statSync(full).isFile() || statSync(full).size > 2_000_000) {
      return [];
    }
    const text = readFileSync(full, 'utf8');
    if (text.includes('\0')) {
      return [];
    }
    return scanText(text).map(finding => ({ file: file.replaceAll('\\', '/'), ...finding }));
  } catch {
    return [];
  }
}

function isScannable(file) {
  const normalized = file.replaceAll('\\', '/');
  return (
    !SKIPPED_FILES.has(normalized) && !SKIPPED_PREFIXES.some(prefix => normalized === prefix.slice(0, -1) || normalized.startsWith(prefix))
  );
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [base, head] = process.argv.slice(2);
  const gitArgs = base && head ? ['diff', '--name-only', `${base}...${head}`] : ['ls-files'];
  const output = execFileSync('git', gitArgs, { encoding: 'utf8' });
  const files = output
    .split(/\r?\n/)
    .map(file => file.trim())
    .filter(Boolean)
    .filter(isScannable);
  const findings = files.flatMap(scanFile);
  if (findings.length > 0) {
    for (const finding of findings) {
      console.error(`FAIL secret-like value detected (${finding.pattern}) in ${finding.file}:${finding.line}`);
    }
    process.exit(1);
  }
  console.log('SECRET_SCAN_OK');
}
