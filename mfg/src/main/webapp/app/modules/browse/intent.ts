export type IntentChip = 'EAT' | 'FUN' | 'SHOP';

export const INTENT_CHIPS: Record<IntentChip, string[]> = {
  EAT: ['food_drink'],
  FUN: ['entertainment'],
  SHOP: ['shopping'],
};

export const categoriesForChips = (chips: IntentChip[]): string[] => {
  const categories: string[] = [];
  for (const chip of chips) {
    for (const category of INTENT_CHIPS[chip] ?? []) {
      if (!categories.includes(category)) {
        categories.push(category);
      }
    }
  }
  return categories;
};
