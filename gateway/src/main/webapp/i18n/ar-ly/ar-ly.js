import merge, { all } from 'deepmerge';

import english from '../en/en.js';

// Gateway-only screens fall back to English until their own ar-ly bundles are translated.
export default merge(english, all(Object.values(import.meta.glob('./*.json', { import: 'default', eager: true }))));
