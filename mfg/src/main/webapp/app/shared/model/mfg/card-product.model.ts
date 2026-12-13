export interface ICardProduct {
  id?: number;
  issuer?: string;
  name?: string;
  network?: string | null;
  type?: string | null;
  tier?: string | null;
  imageUrl?: string | null;
}

export const defaultValue: Readonly<ICardProduct> = {};
