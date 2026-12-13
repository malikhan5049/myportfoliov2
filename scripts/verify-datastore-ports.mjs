#!/usr/bin/env node
// Derives and guards the host ports this monorepo publishes for its datastores.
//
// Host ports are machine-global, not per checkout. A datastore container started
// from any worktree holds its port for every other worktree on this machine, and
// no file in this checkout records that. Choosing the port by counting the apps
// that came before is how `mfg` picked 5434 and collided with a
// `payments-postgresql-1` running from another worktree.
//
// Two modes:
//   node scripts/verify-datastore-ports.mjs                         check (default)
//   node scripts/verify-datastore-ports.mjs --next <family> [--app <name>]
//
// `--next` without `--app` answers "which port does the app I am creating take".
// `--next ... --app <name>` answers the repair question for an app that already
// exists: its own claims are the ones being rewritten, so they are ignored.
//
// Check mode scans every `<app>/src/main/docker/*.yml` and
// `docker-compose/docker-compose.yml`, groups the published host ports by
// datastore family (keyed by the CONTAINER port), and prints the claim map. It
// fails when two different apps publish the same host port, whatever their
// families: host ports are machine-global, so keying duplicates by family would
// miss a postgresql/mysql collision. It also reads each app's
// `application-dev.yml`, `application-prod.yml` and `gradle/liquibase.gradle`
// and fails when a datastore `localhost:<port>` URL disagrees with that app's own
// claim, or is not claimed by any app, so a partial move that updates compose but
// not the app config is caught. The app, not the file, is the collision unit: one
// app may ship alternative compose files for the same store (`store`'s
// `mongodb.yml` and `mongodb-cluster.yml` both publish 27018) because only one of
// them runs at a time. Prints OK and exits 0 when clean.
//
// Next mode prints the first candidate host port for a family that is neither
// claimed by any scanned mapping nor bindable on 127.0.0.1 — the bind probe is
// what catches a datastore that another worktree is running right now. With
// `--app <name>` the app's own `<name>/src/main/docker` claims are ignored, and
// so are the host ports of its own `<name>-*` containers (`docker ps`), so the
// answer is the port that app should already be on. Only the number goes to
// stdout so callers can consume it directly; the reasoning goes to stderr.

import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { dirname, join, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

// Datastore families, keyed by the container port. Any other container port is
// an application port (`8085:8085`, `9005:9005`) and is ignored.
const FAMILIES = new Map([
  [5432, 'postgresql'],
  [3306, 'mysql'],
  [27017, 'mongodb'],
  [7687, 'neo4j-bolt'],
  [7474, 'neo4j-http'],
]);

const DEFAULT_PORT = new Map([...FAMILIES].map(([container, family]) => [family, container]));

const SKIP = new Set(['node_modules', 'build', '.git', '.gradle']);

/** Repo-relative path with forward slashes, for messages and sorting. */
const relative = absolute =>
  absolute
    .slice(ROOT.length + 1)
    .split(sep)
    .join('/');

/** The app a compose file belongs to: its top-level directory, or `docker-compose`. */
const appOf = file => relative(file).split('/')[0];

/** Short syntax: `- [127.0.0.1:]<host>:<container>[/tcp|/udp]`, any indentation. */
const SHORT_MAPPING = /^\s*-\s*["']?(?:\d{1,3}(?:\.\d{1,3}){3}:)?(\d+):(\d+)(?:\/(?:tcp|udp))?["']?\s*(?:#.*)?$/;

/** Long syntax: an item's `published:` and `target:`, in either order. */
const LONG_PUBLISHED = /^\s*(?:-\s*)?published:\s*["']?(\d+)/;
const LONG_TARGET = /^\s*(?:-\s*)?target:\s*["']?(\d+)/;

/** Top-level app directories that ship compose files, sorted for stable output. */
function appDirectories() {
  const directories = [];

  for (const entry of readdirSync(ROOT, { withFileTypes: true })) {
    if (!entry.isDirectory() || SKIP.has(entry.name)) {
      continue;
    }
    try {
      readdirSync(join(ROOT, entry.name, 'src', 'main', 'docker'));
    } catch {
      continue;
    }
    directories.push(entry.name);
  }

  return directories.sort();
}

/** Every compose file that may publish a host port. */
function composeFiles() {
  const files = [];

  for (const app of appDirectories()) {
    const dockerDir = join(ROOT, app, 'src', 'main', 'docker');
    for (const name of readdirSync(dockerDir).filter(candidate => /\.ya?ml$/.test(candidate)).sort()) {
      files.push(join(dockerDir, name));
    }
  }

  const rootCompose = join(ROOT, 'docker-compose', 'docker-compose.yml');
  if (existsSync(rootCompose)) {
    files.push(rootCompose);
  }

  return files;
}

/** Host->container port mappings in one compose file, in file order. */
function mappingsIn(file) {
  const mappings = [];
  // Long-form `ports:` item being collected. `target` and `published` may appear
  // in either order, so the pair is emitted when the item closes.
  let pending = null;

  const lines = readFileSync(file, 'utf8').split(/\r?\n/);

  const flush = () => {
    if (pending !== null && pending.host !== undefined && pending.container !== undefined) {
      mappings.push({ host: pending.host, container: pending.container, line: pending.line });
    }
    pending = null;
  };

  lines.forEach((line, index) => {
    const trimmed = line.trim();
    if (trimmed === '' || trimmed.startsWith('#')) {
      return;
    }

    // A new list item closes the previous long-form pair.
    if (/^-(?:\s|$)/.test(trimmed)) {
      flush();
    }

    const short = line.match(SHORT_MAPPING);
    if (short) {
      mappings.push({ host: Number(short[1]), container: Number(short[2]), line: index + 1 });
      return;
    }

    const published = line.match(LONG_PUBLISHED);
    if (published) {
      pending = { ...(pending ?? {}), host: Number(published[1]), line: pending?.line ?? index + 1 };
      return;
    }

    const target = line.match(LONG_TARGET);
    if (target) {
      pending = { ...(pending ?? {}), container: Number(target[1]), line: pending?.line ?? index + 1 };
    }
  });

  flush();

  return mappings;
}

/** Every datastore host-port claim in the repo, datastore families only. */
function scan() {
  const claims = [];

  for (const file of composeFiles()) {
    for (const mapping of mappingsIn(file)) {
      const family = FAMILIES.get(mapping.container);
      if (family === undefined) {
        continue;
      }
      claims.push({ ...mapping, family, file, app: appOf(file), location: `${relative(file)}:${mapping.line}` });
    }
  }

  return claims;
}

/** App files whose `localhost` URLs must agree with the compose host-port claims. */
const LOCAL_CONFIG_FILES = [
  'src/main/resources/config/application-dev.yml',
  'src/main/resources/config/application-prod.yml',
  'gradle/liquibase.gradle',
];

/** `scheme://localhost:<port>`, including `jdbc:postgresql://` and `r2dbc:postgresql://`. */
const LOCAL_URL = /([a-z][a-z0-9+.-]*(?::[a-z][a-z0-9+.-]*)?):\/\/localhost:(\d+)/gi;

/** Store family implied by a URL scheme, or undefined when it is not a datastore. */
function familyOfScheme(scheme) {
  switch (scheme.toLowerCase().split(':').pop()) {
    case 'postgresql':
    case 'postgres':
      return 'postgresql';
    case 'mysql':
    case 'mariadb':
      return 'mysql';
    case 'mongodb':
      return 'mongodb';
    case 'neo4j':
    case 'bolt':
      return 'neo4j-bolt';
    default:
      return undefined;
  }
}

/**
 * Local URLs that disagree with the compose claims. A datastore `localhost:<port>`
 * in an app's dev, prod or Liquibase config points at the port compose publishes,
 * so updating the compose file without moving these leaves the app broken.
 * Unrecognised schemes are skipped rather than guessed.
 */
function localUrlFindings(claims) {
  const findings = [];

  for (const app of appDirectories()) {
    for (const relativePath of LOCAL_CONFIG_FILES) {
      const file = join(ROOT, app, relativePath);
      if (!existsSync(file)) {
        continue;
      }
      readFileSync(file, 'utf8')
        .split(/\r?\n/)
        .forEach((line, index) => {
          for (const match of line.matchAll(LOCAL_URL)) {
            const family = familyOfScheme(match[1]);
            if (family === undefined) {
              continue;
            }
            const port = Number(match[2]);
            const location = `${app}: ${relative(file)}:${index + 1}`;
            const ownClaims = claims.filter(claim => claim.app === app && claim.family === family);
            if (ownClaims.length > 0) {
              if (!ownClaims.some(claim => claim.host === port)) {
                const expected = [...new Set(ownClaims.map(claim => claim.host))].join(', ');
                findings.push(`${location} uses localhost:${port} but its ${family} host port is ${expected}`);
              }
            } else if (!claims.some(claim => claim.family === family && claim.host === port)) {
              findings.push(`${location} uses localhost:${port} but no app claims a ${family} host port`);
            }
          }
        });
    }
  }

  return findings;
}

/** Resolves true when 127.0.0.1:<port> can be bound right now. */
function isBindable(port) {
  return new Promise(done => {
    const server = createServer();
    server.unref();
    server.once('error', error => {
      if (error.code !== 'EADDRINUSE' && error.code !== 'EACCES') {
        console.error(`note: probe of 127.0.0.1:${port} failed (${error.code ?? error.message}); treating it as taken`);
      }
      done(false);
    });
    server.listen({ port, host: '127.0.0.1', exclusive: true }, () => server.close(() => done(true)));
  });
}

function usage(stream) {
  stream(`Usage:`);
  stream(`  node scripts/verify-datastore-ports.mjs                               check for duplicate datastore host ports`);
  stream(`  node scripts/verify-datastore-ports.mjs --next <family> [--app <name>]  print the next host port for a family`);
  stream(``);
  stream(`Families: ${[...DEFAULT_PORT.keys()].join(', ')}`);
  stream(``);
  stream(`--next answers "which port does the app I am creating take": every claim in`);
  stream(`the repo and every port already bound on 127.0.0.1 is skipped.`);
  stream(`--app <name> answers the repair question for an app that already exists: that`);
  stream(`app's own <name>/src/main/docker claims and the host ports of its own running`);
  stream(`<name>-* containers are ignored, so the output is the port that app should use.`);
}

function check(claims) {
  const failures = [];
  const grouped = new Map();

  for (const claim of claims) {
    // Host ports are machine-global: key on the port alone, not the family, or a
    // cross-family collision (one app's postgresql vs another's mysql) is missed.
    const key = String(claim.host);
    if (!grouped.has(key)) {
      grouped.set(key, []);
    }
    grouped.get(key).push(claim);
  }

  for (const [, owners] of [...grouped].sort(([a], [b]) => Number(a) - Number(b))) {
    // One claim per app: an app's alternative compose files share a mapping.
    const byApp = new Map();
    for (const owner of owners) {
      if (!byApp.has(owner.app)) {
        byApp.set(owner.app, owner);
      }
    }
    if (byApp.size < 2) {
      continue;
    }
    const [first, second] = [...byApp.values()];
    const families = [...new Set(owners.map(owner => owner.family))].join('/');
    failures.push(`DUPLICATE host port ${first.host} (${families}): ${first.location}, ${second.location}`);
  }

  if (failures.length > 0) {
    for (const failure of failures) {
      console.error(`FAIL ${failure}`);
    }
    console.error(`\n${failures.length} datastore port collision(s) found.`);
    process.exit(1);
  }

  const localFailures = localUrlFindings(claims);
  if (localFailures.length > 0) {
    for (const failure of localFailures) {
      console.error(`FAIL ${failure}`);
    }
    console.error(`\n${localFailures.length} datastore local URL problem(s) found.`);
    process.exit(1);
  }

  const families = [...new Set(claims.map(claim => claim.family))].sort();
  for (const family of families) {
    const pairs = [
      ...new Set(
        claims
          .filter(claim => claim.family === family)
          .sort((a, b) => a.host - b.host)
          .map(claim => `${claim.host}=${claim.app}`),
      ),
    ];
    console.log(`${family.padEnd(11)} ${pairs.join(', ')}`);
  }

  console.log(`OK`);
}

/** Host ports published by running containers, or null when docker is unavailable. */
function runningContainers() {
  let output;
  try {
    output = execFileSync('docker', ['ps', '--format', '{{.Names}}|{{.Ports}}'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    });
  } catch {
    return null;
  }

  const containers = [];
  for (const line of output.split(/\r?\n/)) {
    if (line.trim() === '') {
      continue;
    }
    const [name, ports = ''] = line.split('|');
    containers.push({ name: name.trim(), published: [...ports.matchAll(/:(\d+)->/g)].map(match => Number(match[1])) });
  }

  return containers;
}

async function next(family, app) {
  const start = DEFAULT_PORT.get(family);
  if (start === undefined) {
    console.error(`Unknown datastore family: ${family}`);
    usage(console.error);
    process.exit(1);
  }

  const claimed = new Map();
  for (const claim of scan()) {
    // Repairing an existing app: its own declaration is the thing being rewritten.
    if (app !== undefined && claim.app === app) {
      continue;
    }
    if (!claimed.has(claim.host)) {
      claimed.set(claim.host, claim.location);
    }
  }

  const ownPorts = new Map();
  const foreignPorts = new Map();
  if (app !== undefined) {
    const containers = runningContainers();
    if (containers === null) {
      console.error(`warning: docker unavailable, cannot tell whether ${app}'s own container holds the candidate port`);
    }
    for (const container of containers ?? []) {
      const own = container.name === app || container.name.startsWith(`${app}-`);
      const target = own ? ownPorts : foreignPorts;
      for (const port of container.published) {
        if (!target.has(port)) {
          target.set(port, container.name);
        }
      }
    }
  }

  for (let candidate = start; candidate <= start + 1000; candidate++) {
    // Another app's claim always wins, even when this app's own container happens
    // to be sitting on that port: that is the collision being repaired, not a
    // reason to keep it.
    const foreign = foreignPorts.get(candidate);
    if (foreign !== undefined) {
      console.error(`${candidate}: published by ${foreign}`);
      continue;
    }

    const holder = claimed.get(candidate);
    if (holder !== undefined) {
      console.error(`${candidate}: claimed by ${holder}`);
      continue;
    }

    const own = ownPorts.get(candidate);
    if (own !== undefined) {
      console.error(`${candidate}: already published by ${own}, this app's own container`);
      console.log(String(candidate));
      return;
    }

    if (!(await isBindable(candidate))) {
      console.error(`${candidate}: in use on 127.0.0.1 by a process outside this repo`);
      continue;
    }

    console.error(`${family}: ${candidate} is free (store default ${start}, ${candidate - start} skipped)`);
    console.log(String(candidate));
    return;
  }

  console.error(`No free ${family} host port in ${start}..${start + 1000}.`);
  process.exit(1);
}

const args = process.argv.slice(2);

/** Value that follows `name`, or undefined when the flag is absent. */
const flagValue = name => {
  const index = args.indexOf(name);
  return index === -1 ? undefined : args[index + 1];
};

/** Prints a usage error and exits non-zero. */
function fail(message) {
  console.error(message);
  usage(console.error);
  process.exit(1);
}

if (args.includes('--help') || args.includes('-h')) {
  usage(console.log);
} else if (args.includes('--next')) {
  const family = flagValue('--next');
  if (family === undefined || family.startsWith('-')) {
    fail('--next needs a datastore family.');
  }
  const app = flagValue('--app');
  if (args.includes('--app') && (app === undefined || app.startsWith('-'))) {
    fail('--app needs an app name.');
  }
  await next(family, app);
} else if (args.includes('--app')) {
  fail('--app only applies to --next.');
} else if (args.length > 0) {
  console.error(`Unknown argument: ${args[0]}`);
  usage(console.error);
  process.exit(1);
} else {
  check(scan());
}
