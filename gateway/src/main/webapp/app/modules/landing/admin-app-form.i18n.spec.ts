import { describe, expect, it } from 'vitest';

import landing from '../../../i18n/en/landing.json';

const fields = landing.landing.admin.fields;

describe('admin form i18n copy', () => {
  it('has all new field copy keys', () => {
    expect(fields.classificationSelect).toBeTruthy();
    expect(fields.classificationAddNew).toBeTruthy();
    expect(fields.classificationCustom).toBeTruthy();
    expect(fields.developerNone).toBeTruthy();
    expect(fields.menuLinksPlaceholder).toBeTruthy();
    expect(fields.tagsPlaceholder).toBeTruthy();
  });

  it('menu links placeholder is valid JSON', () => {
    const parsed = JSON.parse(fields.menuLinksPlaceholder);
    expect(typeof parsed).toBe('object');
    expect(parsed).not.toBeNull();
  });
});
