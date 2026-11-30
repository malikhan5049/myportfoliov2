import { describe, expect, it } from 'vitest';
import {
  ACCEPTED_COVER_TYPES,
  COVER_ACCEPT_ATTRIBUTE,
  MAX_COVER_BYTES,
  adminCoverErrorKey,
  cardCoverErrorKey,
  readCoverAsDataUrl,
  validateCoverFile,
} from './cover-upload';

const file = (name: string, type: string, size = 8) => new File([new Uint8Array(size)], name, { type });

describe('validateCoverFile', () => {
  it('accepts every advertised image type', () => {
    for (const type of ['image/png', 'image/jpeg', 'image/gif', 'image/webp']) {
      expect(validateCoverFile(file('a', type))).toBeNull();
    }
  });

  it('accepts a file exactly at the cap and rejects one byte over', () => {
    expect(validateCoverFile(file('a.png', 'image/png', MAX_COVER_BYTES))).toBeNull();
    expect(validateCoverFile(file('a.png', 'image/png', MAX_COVER_BYTES + 1))).toBe('coverTooLarge');
  });

  it('rejects SVG and unrecognized or empty MIME types as wrong type', () => {
    for (const type of ['image/svg+xml', 'image/bmp', '']) {
      expect(validateCoverFile(file('a', type))).toBe('coverWrongType');
    }
  });

  it('exposes a comma separated accept attribute of exactly the accepted types', () => {
    expect(COVER_ACCEPT_ATTRIBUTE).toBe('image/png,image/jpeg,image/gif,image/webp');
    expect(COVER_ACCEPT_ATTRIBUTE).toBe(ACCEPTED_COVER_TYPES.join(','));
  });

  it('maps reasons to the card and admin key scopes', () => {
    expect(cardCoverErrorKey('coverTooLarge')).toBe('landing.card.coverTooLarge');
    expect(adminCoverErrorKey('coverWrongType')).toBe('landing.admin.errors.coverWrongType');
  });
});

describe('readCoverAsDataUrl', () => {
  it('prefixes the base64 payload with the file MIME type', async () => {
    await expect(readCoverAsDataUrl(file('a.png', 'image/png'))).resolves.toMatch(/^data:image\/png;base64,[A-Za-z0-9+/=]+$/);
  });
});
