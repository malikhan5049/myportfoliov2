#!/usr/bin/env node
// Verifies the PWA app-store icons for gateway, blog and store.
//
// For every icon it asserts:
//   - the file starts with the PNG signature 89 50 4E 47 0D 0A 1A 0A
//   - the IHDR chunk is the first chunk
//   - the IHDR width/height (bytes 16..23, big-endian) are square and equal
//     to the size encoded in the file name (my-app-store-icon-<size>.png)
//
// Usage: node scripts/verify-icons.mjs
// Prints ICONS_OK and exits 0 when all icons pass, otherwise prints every
// failure and exits non-zero.

import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

const APPS = ['gateway', 'blog', 'store', 'orders', 'payments', 'mfg'];
const SIZES = [192, 256, 384, 512];

const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

const iconPath = (app, size) => join(ROOT, app, 'src', 'main', 'webapp', 'content', 'images', `my-app-store-icon-${size}.png`);

/** Returns an error message, or null when the icon is valid. */
function checkIcon(file, expectedSize) {
  let buf;
  try {
    buf = readFileSync(file);
  } catch (error) {
    return `cannot read file (${error.code ?? error.message})`;
  }

  if (buf.length < 24) {
    return `file too short for a PNG header (${buf.length} bytes)`;
  }

  if (!buf.subarray(0, 8).equals(PNG_SIGNATURE)) {
    return `invalid PNG signature (${buf.subarray(0, 8).toString('hex')})`;
  }

  if (buf.subarray(12, 16).toString('latin1') !== 'IHDR') {
    return `first chunk is not IHDR (${buf.subarray(12, 16).toString('latin1')})`;
  }

  const width = buf.readUInt32BE(16);
  const height = buf.readUInt32BE(20);

  if (width !== height) {
    return `not square: ${width}x${height}`;
  }

  if (width !== expectedSize) {
    return `wrong size: expected ${expectedSize}x${expectedSize}, found ${width}x${height}`;
  }

  return null;
}

const failures = [];

for (const app of APPS) {
  for (const size of SIZES) {
    const file = iconPath(app, size);
    const relative = `${app}/src/main/webapp/content/images/my-app-store-icon-${size}.png`;
    const error = checkIcon(file, size);
    if (error) {
      failures.push(`${relative}: ${error}`);
    }
  }
}

if (failures.length > 0) {
  for (const failure of failures) {
    console.error(`FAIL ${failure}`);
  }
  console.error(`\n${failures.length} of ${APPS.length * SIZES.length} icons failed verification.`);
  process.exit(1);
}

console.log(`ICONS_OK (${APPS.length * SIZES.length} icons verified)`);
