import { describe, expect, it } from 'vitest';

import arabicGlobal from '../../i18n/ar-ly/global.json';
import bundle from '../../i18n/ar-ly/ar-ly.js';
import english from '../../i18n/en/en.js';

describe('gateway ar-ly bundle', () => {
  it('loads Arabic shell strings', () => {
    expect(bundle.global.menu.home).toBe('الصفحة الرئيسية');
    expect(bundle.global.title).toBe('البوابة');
  });

  it('falls back to English for untranslated gateway bundles', () => {
    const fallbackKey = Object.keys(english).find(key => !(key in arabicGlobal));
    expect(fallbackKey).toBeDefined();
    if (!fallbackKey) return;
    expect(bundle[fallbackKey]).toEqual(english[fallbackKey]);
  });
});
