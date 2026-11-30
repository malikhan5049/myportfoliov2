import dayjs from 'dayjs';

export interface IAppCard {
  id?: number;
  title?: string;
  description?: string;
  classification?: string;
  tags?: string | null;
  internal?: boolean;
  serviceKey?: string | null;
  developerName?: string | null;
  developerAvatarUrl?: string | null;
  coverImageUrl?: string | null;
  targetUrl?: string;
  repoUrl?: string | null;
  appStoreUrl?: string | null;
  menuLinks?: string | null;
  addedDate?: dayjs.Dayjs;
  setupMinutes?: number | null;
  upvotes?: number;
  downvotes?: number;
  commentCount?: number;
  impressions?: number;
}

export const defaultValue: Readonly<IAppCard> = {
  internal: false,
};
