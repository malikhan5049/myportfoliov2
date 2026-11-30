import { toBase64 } from 'app/shared/jhipster/data-utils';

export const MAX_COVER_BYTES = 1048576;

export const ACCEPTED_COVER_TYPES: string[] = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'];

export const COVER_ACCEPT_ATTRIBUTE = ACCEPTED_COVER_TYPES.join(',');

export type CoverValidationError = 'coverTooLarge' | 'coverWrongType';

export const validateCoverFile = (file: File): CoverValidationError | null => {
  if (!ACCEPTED_COVER_TYPES.includes(file.type)) {
    return 'coverWrongType';
  }
  if (file.size > MAX_COVER_BYTES) {
    return 'coverTooLarge';
  }
  return null;
};

export const cardCoverErrorKey = (error: CoverValidationError): string => `landing.card.${error}`;

export const adminCoverErrorKey = (error: CoverValidationError): string => `landing.admin.errors.${error}`;

export const readCoverAsDataUrl = (file: File): Promise<string> =>
  new Promise<string>(resolve => toBase64(file, base64 => resolve(`data:${file.type};base64,${base64}`)));
