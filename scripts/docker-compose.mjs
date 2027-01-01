#!/usr/bin/env node
// Starts the docker-compose stack, optionally limited to named services.
//
// Usage:
//   node scripts/docker-compose.mjs [--help]
//   node scripts/docker-compose.mjs [service ...]
//
// With no arguments only the gateway, Consul and the consul config loader are
// started. Named services are added after them (Compose's own depends_on pulls
// each app's database and Keycloak). Unknown names fail before docker runs.

import { spawn } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

export const COMPOSE_FILE = 'docker-compose/docker-compose.yml';

// The apps need Consul and the shared JWT secret held by consul-config-loader,
// and the gateway is the entry point, so these are always started.
export const ALWAYS_SERVICES = ['gateway', 'consul', 'consul-config-loader'];

// Valid names on the command line. The always-started services are accepted
// as harmless duplicates; anything else is rejected.
export const VALID_SERVICES = ['gateway', 'mfg', 'blog', 'store', 'orders', 'payments'];

export function usage() {
  return [
    'Usage: node scripts/docker-compose.mjs [service ...]',
    '',
    'Starts the compose stack with the gateway, Consul and consul-config-loader,',
    'plus any named services (comma-separated or space-separated).',
    '',
    `Valid services: ${VALID_SERVICES.join(', ')}`,
    '',
    'Examples:',
    '  npm run docker-compose',
    '  npm run docker-compose -- mfg blog payments',
    '  npm run docker-compose -- mfg,blog',
  ].join('\n');
}

export function resolveServices(args = []) {
  const requested = [];
  for (const arg of args) {
    for (const piece of String(arg).split(',')) {
      const name = piece.trim();
      if (name) {
        requested.push(name);
      }
    }
  }

  const unknown = [...new Set(requested.filter(name => !VALID_SERVICES.includes(name)))];
  if (unknown.length > 0) {
    const error = new Error(`Unknown service: ${unknown.join(', ')}. Valid services: ${VALID_SERVICES.join(', ')}`);
    error.code = 'UNKNOWN_SERVICE';
    error.unknown = unknown;
    throw error;
  }

  const services = [];
  for (const name of [...ALWAYS_SERVICES, ...requested]) {
    if (!services.includes(name)) {
      services.push(name);
    }
  }
  return { services };
}

export function buildComposeArgs(services) {
  return ['compose', '-f', COMPOSE_FILE, 'up', '--wait', ...services];
}

export function spawnDocker(args, { cwd = ROOT, spawnImpl = spawn } = {}) {
  return new Promise((resolvePromise, reject) => {
    const child = spawnImpl('docker', args, { cwd, stdio: 'inherit', shell: false });
    child.on('error', reject);
    child.on('exit', (code, signal) => {
      if (signal) {
        reject(new Error(`docker compose terminated by signal ${signal}`));
      } else {
        resolvePromise(code ?? 1);
      }
    });
  });
}

export async function main(args = [], { stdout = process.stdout, stderr = process.stderr, run = spawnDocker, cwd = ROOT } = {}) {
  if (args.some(arg => arg === '--help' || arg === '-h')) {
    stdout.write(`${usage()}\n`);
    return 0;
  }

  let services;
  try {
    ({ services } = resolveServices(args));
  } catch (error) {
    stderr.write(`FAIL ${error.message}\n`);
    return 1;
  }

  try {
    return await run(buildComposeArgs(services), { cwd });
  } catch (error) {
    stderr.write(`FAIL ${error.message}\n`);
    return 1;
  }
}

const entryPoint = process.argv[1] ? resolve(process.argv[1]) : '';
if (entryPoint === fileURLToPath(import.meta.url)) {
  process.exitCode = await main(process.argv.slice(2));
}
