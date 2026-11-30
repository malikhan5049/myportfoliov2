import { describe, expect, it } from 'vitest';

import { ADD_NEW_CLASSIFICATION, collectClassifications, userDisplayName } from './admin-app-form.utils';

describe('collectClassifications', () => {
  it('returns a sorted, deduped list of trimmed non-empty values', () => {
    const cards = [
      { classification: ' Data ' },
      { classification: 'Platform' },
      { classification: 'Data' },
      { classification: '  ' },
      { classification: undefined },
    ] as Parameters<typeof collectClassifications>[0];

    expect(collectClassifications(cards)).toEqual(['Data', 'Platform']);
  });

  it('returns an empty list when no cards are loaded', () => {
    expect(collectClassifications([])).toEqual([]);
  });
});

describe('userDisplayName', () => {
  it('uses the login when no name is present', () => {
    expect(userDisplayName({ login: 'admin', firstName: undefined, lastName: undefined })).toBe('admin');
  });

  it('prefers the full name when present', () => {
    expect(userDisplayName({ login: 'jdoe', firstName: 'Jane', lastName: 'Doe' })).toBe('Jane Doe');
  });
});

describe('ADD_NEW_CLASSIFICATION', () => {
  it('exposes the add-new sentinel', () => {
    expect(ADD_NEW_CLASSIFICATION).toBe('__add_new__');
  });
});
