#!/usr/bin/env node
// Unit tests for scripts/docker-compose.mjs using the Node built-in test
// runner. Run with: node --test scripts/docker-compose.test.mjs

import assert from 'node:assert/strict';
import { EventEmitter } from 'node:events';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  ALWAYS_SERVICES,
  COMPOSE_FILE,
  VALID_SERVICES,
  buildComposeArgs,
  main,
  resolveServices,
  spawnDocker,
  usage,
} from './docker-compose.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

function captureStream() {
  let output = '';
  return {
    stream: {
      write(chunk) {
        output += String(chunk);
        return true;
      },
    },
    text: () => output,
  };
}

test('no arguments starts the gateway, Consul and consul-config-loader only', () => {
  assert.deepEqual(resolveServices([]), { services: ['gateway', 'consul', 'consul-config-loader'] });
  assert.deepEqual(resolveServices(), { services: ['gateway', 'consul', 'consul-config-loader'] });
});

test('named services are appended after the always-started services in given order', () => {
  assert.deepEqual(resolveServices(['mfg', 'blog', 'payments']), {
    services: ['gateway', 'consul', 'consul-config-loader', 'mfg', 'blog', 'payments'],
  });
});

test('comma-separated services in one argument are split', () => {
  assert.deepEqual(resolveServices(['mfg,blog']), {
    services: ['gateway', 'consul', 'consul-config-loader', 'mfg', 'blog'],
  });
  assert.deepEqual(resolveServices(['mfg, blog', 'store']), {
    services: ['gateway', 'consul', 'consul-config-loader', 'mfg', 'blog', 'store'],
  });
});

test('duplicate arguments and the gateway are deduplicated in order', () => {
  assert.deepEqual(resolveServices(['mfg', 'mfg', 'gateway', 'blog', 'gateway', 'mfg,blog']), {
    services: ['gateway', 'consul', 'consul-config-loader', 'mfg', 'blog'],
  });
});

test('unknown service names are rejected with the valid services listed', () => {
  assert.throws(
    () => resolveServices(['mfg', 'foo']),
    error => {
      assert.equal(error.code, 'UNKNOWN_SERVICE');
      assert.deepEqual(error.unknown, ['foo']);
      assert.match(error.message, /foo/);
      for (const name of VALID_SERVICES) {
        assert.ok(error.message.includes(name), `error message must list ${name}`);
      }
      return true;
    },
  );
});

test('comma argument with an unknown name is rejected', () => {
  assert.throws(() => resolveServices(['mfg,nope']), /Unknown service: nope/);
});

test('buildComposeArgs produces the compose up command', () => {
  assert.deepEqual(buildComposeArgs(['gateway', 'mfg']), ['compose', '-f', COMPOSE_FILE, 'up', '--wait', 'gateway', 'mfg']);
  assert.equal(COMPOSE_FILE, 'docker-compose/docker-compose.yml');
});

test('spawnDocker runs docker from the repo root with inherited stdio and returns the exit code', async () => {
  const calls = [];
  const spawnImpl = (command, args, options) => {
    calls.push({ command, args, options });
    const child = new EventEmitter();
    queueMicrotask(() => child.emit('exit', 3, null));
    return child;
  };

  const code = await spawnDocker(buildComposeArgs(['gateway']), { spawnImpl });

  assert.equal(code, 3);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].command, 'docker');
  assert.deepEqual(calls[0].args, ['compose', '-f', 'docker-compose/docker-compose.yml', 'up', '--wait', 'gateway']);
  assert.equal(calls[0].options.cwd, ROOT);
  assert.equal(calls[0].options.stdio, 'inherit');
  assert.equal(calls[0].options.shell, false);
});

test('spawnDocker rejects when the child emits an error', async () => {
  const spawnImpl = () => {
    const child = new EventEmitter();
    queueMicrotask(() => child.emit('error', new Error('spawn docker ENOENT')));
    return child;
  };

  await assert.rejects(() => spawnDocker(buildComposeArgs(['gateway']), { spawnImpl }), /ENOENT/);
});

test('main invokes the runner with the resolved compose command and returns its exit code', async () => {
  const calls = [];
  const stdout = captureStream();
  const stderr = captureStream();
  const run = async (args, options) => {
    calls.push({ args, options });
    return 7;
  };

  const code = await main(['mfg', 'blog'], { run, stdout: stdout.stream, stderr: stderr.stream });

  assert.equal(code, 7);
  assert.equal(calls.length, 1);
  assert.deepEqual(calls[0].args, buildComposeArgs(['gateway', 'consul', 'consul-config-loader', 'mfg', 'blog']));
  assert.equal(calls[0].options.cwd, ROOT);
  assert.equal(stdout.text(), '');
  assert.equal(stderr.text(), '');
});

test('main rejects unknown services without invoking the runner', async () => {
  const calls = [];
  const stdout = captureStream();
  const stderr = captureStream();
  const run = async args => {
    calls.push(args);
    return 0;
  };

  const code = await main(['foo'], { run, stdout: stdout.stream, stderr: stderr.stream });

  assert.notEqual(code, 0);
  assert.equal(calls.length, 0);
  assert.equal(stdout.text(), '');
  assert.match(stderr.text(), /^FAIL Unknown service: foo\./);
  for (const name of VALID_SERVICES) {
    assert.ok(stderr.text().includes(name), `stderr must list ${name}`);
  }
});

test('main prints usage and succeeds for --help and -h without invoking the runner', async () => {
  for (const flag of ['--help', '-h']) {
    const calls = [];
    const stdout = captureStream();
    const stderr = captureStream();
    const run = async args => {
      calls.push(args);
      return 0;
    };

    const code = await main([flag], { run, stdout: stdout.stream, stderr: stderr.stream });

    assert.equal(code, 0);
    assert.equal(calls.length, 0);
    assert.equal(stderr.text(), '');
    assert.equal(stdout.text(), `${usage()}\n`);
    assert.match(stdout.text(), /Valid services: gateway, mfg, blog, store, orders, payments/);
  }
});

test('main reports a runner failure to stderr and returns non-zero', async () => {
  const stdout = captureStream();
  const stderr = captureStream();
  const run = async () => {
    throw new Error('spawn docker ENOENT');
  };

  const code = await main([], { run, stdout: stdout.stream, stderr: stderr.stream });

  assert.equal(code, 1);
  assert.equal(stderr.text(), 'FAIL spawn docker ENOENT\n');
});

test('package.json wires docker-compose to the script and ci:e2e:prepare to the full stack', () => {
  const pkg = JSON.parse(readFileSync(join(ROOT, 'package.json'), 'utf8'));

  assert.equal(pkg.scripts['docker-compose'], 'node scripts/docker-compose.mjs');
  assert.equal(pkg.scripts['docker-compose:down'], 'docker compose -f docker-compose/docker-compose.yml down');

  const prepare = pkg.scripts['ci:e2e:prepare'];
  const prefix = 'npm run docker-compose -- ';
  assert.ok(prepare.startsWith(prefix), `ci:e2e:prepare must pass services to docker-compose (got ${prepare})`);
  const requested = prepare.slice(prefix.length).split(/\s+/).filter(Boolean);
  const { services } = resolveServices(requested);
  for (const app of ['gateway', 'mfg', 'blog', 'store', 'orders', 'payments']) {
    assert.ok(services.includes(app), `ci:e2e:prepare must start ${app}`);
  }
  for (const always of ALWAYS_SERVICES) {
    assert.ok(services.includes(always), `ci:e2e:prepare must start ${always}`);
  }
});
