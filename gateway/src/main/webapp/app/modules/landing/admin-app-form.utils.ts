import type { IAppCard } from 'app/shared/model/app-card.model';
import type { IUser } from 'app/shared/model/user.model';

export const ADD_NEW_CLASSIFICATION = '__add_new__';

export const collectClassifications = (cards: readonly Pick<IAppCard, 'classification'>[]): string[] => {
  const seen = new Set<string>();
  for (const card of cards) {
    const value = card?.classification;
    if (typeof value === 'string') {
      const trimmed = value.trim();
      if (trimmed) {
        seen.add(trimmed);
      }
    }
  }
  return [...seen].sort((a, b) => a.localeCompare(b));
};

export const userDisplayName = (user: Pick<IUser, 'login' | 'firstName' | 'lastName'>): string => {
  const fullName = `${user?.firstName ?? ''} ${user?.lastName ?? ''}`.trim();
  return fullName || user?.login || '';
};
