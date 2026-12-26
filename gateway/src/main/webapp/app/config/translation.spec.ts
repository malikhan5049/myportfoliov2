import { describe, expect, it } from 'vitest';

import { isRTL, languages, locales, setTextDirection } from './translation';

describe('translation config', () => {
  it('offers English and Arabic locales', () => {
    expect(locales).toEqual(['ar-ly', 'en']);
    expect(languages.en).toEqual({ name: 'English' });
    expect(languages['ar-ly']).toEqual({ name: 'العربية', rtl: true });
  });

  it('marks Arabic as right-to-left', () => {
    expect(isRTL('ar-ly')).toBe(true);
    expect(isRTL('en')).toBeFalsy();
  });

  it('sets the document text direction from the locale', () => {
    setTextDirection('ar-ly');
    expect(document.documentElement.getAttribute('dir')).toBe('rtl');
    setTextDirection('en');
    expect(document.documentElement.getAttribute('dir')).toBe('ltr');
  });
});
