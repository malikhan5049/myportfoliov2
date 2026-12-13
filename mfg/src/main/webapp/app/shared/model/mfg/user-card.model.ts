import { ICardProduct } from 'app/shared/model/mfg/card-product.model';

export interface IUserCard {
  id?: number;
  userKey?: string;
  label?: string | null;
  cardProduct?: ICardProduct;
}

export const defaultValue: Readonly<IUserCard> = {};
