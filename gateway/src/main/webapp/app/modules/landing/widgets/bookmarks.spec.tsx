import React from 'react';
import { beforeEach, describe, expect, it } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { engagementStorageKey, useEngagement } from '../engagement';
import BookmarksWidget from './bookmarks';

const translations = {
  'landing.widget.bookmarksEmpty': 'No bookmarks yet',
  'landing.widget.bookmarksCard': 'Service {{ id }}',
};

const placement = { id: 'bookmarks-1', kind: 'bookmarks' as const, size: 'small' as const, slot: 0 };

const cards: IAppCard[] = [
  { id: 7, title: 'Service 7', classification: 'Productivity' },
  { id: 10, title: 'Service 10' },
];

/** Toggles the bookmark through the same hook the card footer uses, so the widget sees a real overlay write. */
function Harness() {
  const engagement = useEngagement('7', { upvotes: 0, downvotes: 0, commentCount: 0, impressions: 0 });

  return (
    <>
      <button type="button" onClick={engagement.toggleBookmark}>
        bookmark
      </button>
      <BookmarksWidget placement={placement} cards={cards} />
    </>
  );
}

describe('BookmarksWidget', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
    window.localStorage.clear();
  });

  it('re-reads the bookmark ids when the engagement state changes', async () => {
    render(
      <MemoryRouter>
        <Harness />
      </MemoryRouter>,
    );

    expect(screen.getByText('No bookmarks yet')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'bookmark' }));

    await waitFor(() => expect(screen.getByRole('link', { name: 'Service 7' })).toBeTruthy());
    expect(screen.getByRole('link', { name: 'Service 7' }).getAttribute('href')).toBe('/app-card/7');
  });

  it('lists the stored bookmarks in id order', () => {
    for (const id of ['10', '7']) {
      window.localStorage.setItem(engagementStorageKey(id), JSON.stringify({ version: 1, bookmarked: true }));
    }

    render(
      <MemoryRouter>
        <BookmarksWidget placement={placement} cards={cards} />
      </MemoryRouter>,
    );

    expect(screen.getAllByRole('link').map(link => link.textContent)).toEqual(['Service 7', 'Service 10']);
  });
});
