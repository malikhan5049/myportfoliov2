import type { OfferCategory } from './api/types';

export type IntentChip = 'EAT' | 'FUN' | 'SHOP';

export const INTENT_CHIPS: Record<IntentChip, OfferCategory[]> = {
  EAT: ['DINING', 'GROCERY'],
  FUN: ['ENTERTAINMENT'],
  SHOP: ['SHOPPING'],
};

export const categoriesForChips = (chips: IntentChip[]): OfferCategory[] => {
  const categories: OfferCategory[] = [];
  for (const chip of chips) {
    for (const category of INTENT_CHIPS[chip] ?? []) {
      if (!categories.includes(category)) {
        categories.push(category);
      }
    }
  }
  return categories;
};
