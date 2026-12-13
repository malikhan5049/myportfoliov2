import { EligibilityKind } from 'app/shared/model/enumerations/eligibility-kind.model';
import { ICardProduct } from 'app/shared/model/mfg/card-product.model';
import { IMembershipProgramme } from 'app/shared/model/mfg/membership-programme.model';
import { IOffer } from 'app/shared/model/mfg/offer.model';

export interface IEligibilityRule {
  id?: number;
  kind?: keyof typeof EligibilityKind;
  textEn?: string | null;
  textAr?: string | null;
  offer?: IOffer;
  cardProduct?: ICardProduct | null;
  programme?: IMembershipProgramme | null;
}

export const defaultValue: Readonly<IEligibilityRule> = {};
