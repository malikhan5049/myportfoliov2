import { existsSync, readFileSync } from 'node:fs';
import { resolve as resolvePath } from 'node:path';

import { describe, expect, it } from 'vitest';

import { CITIES, CITY_REGISTRY, cityLabelKey, isCityKey } from './cities';

const locateFile = (candidates: string[], label: string): string => {
  const found = candidates.map(candidate => resolvePath(process.cwd(), candidate)).find(candidate => existsSync(candidate));
  if (!found) {
    throw new Error(`${label} not found`);
  }
  return found;
};

const readCitiesCsv = (): Record<string, string>[] => {
  const file = locateFile(['src/main/resources/seed/cities.csv', 'mfg/src/main/resources/seed/cities.csv'], 'cities.csv');
  const lines = readFileSync(file, 'utf8')
    .replace(/^\uFEFF/, '')
    .split(/\r?\n/)
    .map(line => line.trim())
    .filter(line => line.length > 0);
  const header = lines[0].split(',');
  return lines.slice(1).map(line => {
    const cells = line.split(',');
    return Object.fromEntries(header.map((column, index) => [column, cells[index] ?? '']));
  });
};

const readCityLabels = (locale: string): Record<string, unknown> => {
  const file = locateFile(
    [`src/main/webapp/i18n/${locale}/mfgBrowse.json`, `mfg/src/main/webapp/i18n/${locale}/mfgBrowse.json`, `i18n/${locale}/mfgBrowse.json`],
    `mfgBrowse.json for ${locale}`,
  );
  const bundle = JSON.parse(readFileSync(file, 'utf8')) as {
    mfgBrowse?: { city?: Record<string, unknown> };
  };
  return bundle.mfgBrowse?.city ?? {};
};

const flatten = (value: unknown, prefix = ''): Record<string, string> => {
  if (typeof value === 'string') {
    return { [prefix]: value };
  }
  if (value && typeof value === 'object') {
    return Object.entries(value as Record<string, unknown>).reduce<Record<string, string>>((acc, [key, child]) => {
      const path = prefix ? `${prefix}.${key}` : key;
      return { ...acc, ...flatten(child, path) };
    }, {});
  }
  return { [prefix]: '' };
};

describe('city registry drift guard', () => {
  it('mirrors the shipped cities.csv rows in order', () => {
    const rows = readCitiesCsv();
    expect(rows).toHaveLength(23);

    const fromCsv = rows.map(row => ({
      key: row.city_key,
      nameEn: row.name_en,
      nameAr: row.name_ar,
      latitude: Number(row.latitude),
      longitude: Number(row.longitude),
      region: row.region,
    }));
    const fromRegistry = CITY_REGISTRY.map(entry => ({
      key: entry.key,
      nameEn: entry.nameEn,
      nameAr: entry.nameAr,
      latitude: entry.latitude,
      longitude: entry.longitude,
      region: entry.region,
    }));

    expect(CITIES).toHaveLength(23);
    expect(fromRegistry).toEqual(fromCsv);
    for (const entry of CITY_REGISTRY) {
      expect(entry.labelKey).toBe(cityLabelKey(entry.key));
    }
  });

  it('labels every city in en and ar-ly exactly like cities.csv with no orphan city keys', () => {
    const en = flatten(readCityLabels('en'));
    const ar = flatten(readCityLabels('ar-ly'));
    const expectedLabels = CITY_REGISTRY.map(entry => entry.key.toLowerCase()).sort();

    expect(Object.keys(en).sort()).toEqual(expectedLabels);
    expect(Object.keys(ar).sort()).toEqual(expectedLabels);

    for (const entry of CITY_REGISTRY) {
      const leaf = entry.key.toLowerCase();
      expect(en[leaf], `en mfgBrowse.city.${leaf}`).toBe(entry.nameEn);
      expect(ar[leaf], `ar-ly mfgBrowse.city.${leaf}`).toBe(entry.nameAr);
      expect(en[leaf].trim(), `en mfgBrowse.city.${leaf}`).not.toBe('');
      expect(ar[leaf].trim(), `ar-ly mfgBrowse.city.${leaf}`).not.toBe('');
    }
  });

  it('exposes cityLabelKey and the isCityKey guard', () => {
    expect(cityLabelKey('AL_AHSA')).toBe('mfgBrowse.city.al_ahsa');

    for (const city of CITIES) {
      expect(isCityKey(city.key)).toBe(true);
    }
    expect(isCityKey('UNKNOWN')).toBe(false);
    expect(isCityKey('riyadh')).toBe(false);
    expect(isCityKey('')).toBe(false);
  });
});
