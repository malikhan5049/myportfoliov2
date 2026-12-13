#!/usr/bin/env node
// Verifies the application favicon.ico files for gateway, blog and store.
//
// For every favicon it asserts:
//   - the file is at least a 6-byte ICONDIR and starts 00 00 01 00 NN 00
//   - every ICONDIRENTRY's offset + size stays inside the file
//   - every embedded image is a PNG (PNG-in-ICO, Vista+)
//   - every entry's declared width/height matches its PNG IHDR
//   - a 32x32 and a 48x48 entry are present
//
// Usage: node scripts/verify-favicons.mjs
// Prints FAVICON_OK <path> per file and exits 0, otherwise prints every
// failure and exits non-zero.

import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..');

const APPS = ['gateway', 'blog', 'store', 'orders', 'payments', 'mfg'];
const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const REQUIRED_SIZES = [32, 48];

/** Returns { errors: string[], sizes: number[] } for one ICO file. */
function inspect(file) {
  const errors = [];
  let buf;
  try {
    buf = readFileSync(file);
  } catch (error) {
    return { errors: [`cannot read file (${error.code ?? error.message})`], sizes: [] };
  }

  if (buf.length < 6) return { errors: [`file too short for ICONDIR (${buf.length} bytes)`], sizes: [] };
  if (buf.readUInt16LE(0) !== 0) errors.push(`ICONDIR reserved is not 0 (${buf.readUInt16LE(0)})`);
  if (buf.readUInt16LE(2) !== 1) errors.push(`ICONDIR type is not 1 (${buf.readUInt16LE(2)})`);

  const count = buf.readUInt16LE(4);
  if (count < 1) errors.push(`ICONDIR declares ${count} images`);
  if (buf.length < 6 + count * 16) {
    errors.push(`truncated: ${count} entries need ${6 + count * 16} bytes, file has ${buf.length}`);
    return { errors, sizes: [] };
  }

  const sizes = [];
  for (let i = 0; i < count; i += 1) {
    const at = 6 + i * 16;
    const width = buf.readUInt8(at) || 256;
    const height = buf.readUInt8(at + 1) || 256;
    const bpp = buf.readUInt16LE(at + 6);
    const bytesInRes = buf.readUInt32LE(at + 8);
    const offset = buf.readUInt32LE(at + 12);
    const label = `entry ${i} (${width}x${height})`;

    if (width !== height) errors.push(`${label}: not square`);
    if (bpp !== 32) errors.push(`${label}: bitCount is ${bpp}, expected 32`);
    if (offset + bytesInRes > buf.length) {
      errors.push(`${label}: offset ${offset} + size ${bytesInRes} exceeds file length ${buf.length}`);
      continue;
    }

    const blob = buf.subarray(offset, offset + bytesInRes);
    if (blob.length < 26 || !blob.subarray(0, 8).equals(PNG_SIGNATURE)) {
      errors.push(`${label}: payload is not a PNG`);
      continue;
    }
    if (blob.subarray(12, 16).toString('latin1') !== 'IHDR') {
      errors.push(`${label}: PNG first chunk is not IHDR`);
      continue;
    }

    const ihdrWidth = blob.readUInt32BE(16);
    const ihdrHeight = blob.readUInt32BE(20);
    if (ihdrWidth !== width || ihdrHeight !== height) {
      errors.push(`${label}: entry declares ${width}x${height} but PNG IHDR is ${ihdrWidth}x${ihdrHeight}`);
    }
    sizes.push(width);
  }

  for (const size of REQUIRED_SIZES) {
    if (!sizes.includes(size)) errors.push(`missing a ${size}x${size} entry (found: ${sizes.join(', ') || 'none'})`);
  }

  return { errors, sizes };
}

const failures = [];

for (const app of APPS) {
  const file = join(ROOT, app, 'src', 'main', 'webapp', 'favicon.ico');
  const relative = `${app}/src/main/webapp/favicon.ico`;
  const { errors, sizes } = inspect(file);
  if (errors.length > 0) {
    failures.push({ relative, errors });
  } else {
    console.log(`FAVICON_OK ${relative} (${sizes.length} PNG entries: ${sizes.map(s => `${s}x${s}`).join(', ')})`);
  }
}

if (failures.length > 0) {
  for (const { relative, errors } of failures) {
    for (const error of errors) console.error(`FAIL ${relative}: ${error}`);
  }
  console.error(`\n${failures.length} of ${APPS.length} favicons failed verification.`);
  process.exit(1);
}
