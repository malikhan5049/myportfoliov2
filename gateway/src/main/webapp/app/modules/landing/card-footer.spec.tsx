import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

const { requestMock } = vi.hoisted(() => ({ requestMock: vi.fn() }));

vi.mock('axios', () => ({
  default: { get: requestMock, post: requestMock, put: requestMock, patch: requestMock, delete: requestMock },
}));

const writeTextMock = vi.fn(() => Promise.resolve());

import { useEngagement, type EngagementCounts } from './engagement';
import { CardBookmark, CardFooter } from './card-footer';

const translations = {
  'landing.engagement.upvote': 'Upvote',
  'landing.engagement.downvote': 'Downvote',
  'landing.engagement.comments': 'Comments',
  'landing.engagement.impressions': 'Views',
  'landing.engagement.share': 'Copy link',
  'landing.engagement.copied': 'Link copied',
  'landing.engagement.bookmark': 'Bookmark',
  'landing.engagement.removeBookmark': 'Remove bookmark',
  'landing.engagement.commentsTitle': 'Comments',
  'landing.engagement.commentsEmpty': 'No comments yet',
  'landing.engagement.commentPlaceholder': 'Write a comment',
  'landing.engagement.addComment': 'Post comment',
  'landing.engagement.close': 'Close',
  'landing.engagement.explainerTitle': 'What views mean',
  'landing.engagement.explainerBody': 'Each card counts one view per session. Views stay local in this phase.',
};

const initial: EngagementCounts = { upvotes: 5, downvotes: 1, commentCount: 2, impressions: 10 };

function Harness({ cardId = '7', counts = initial }: { cardId?: string; counts?: EngagementCounts }) {
  const engagement = useEngagement(cardId, counts);
  return (
    <div>
      <CardBookmark engagement={engagement} />
      <CardFooter engagement={engagement} />
    </div>
  );
}

const byCy = (root: ParentNode, cy: string) => {
  const element = root.querySelector(`[data-cy="${cy}"]`);
  expect(element).not.toBeNull();
  return element as HTMLElement;
};

const readCount = (root: ParentNode, cy: string) => byCy(root, cy).textContent?.trim();

beforeEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
  requestMock.mockClear();
  writeTextMock.mockClear();
  Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: writeTextMock } });
  TranslatorContext.setDefaultLocale('en');
  TranslatorContext.setLocale('en');
  TranslatorContext.registerTranslations('en', translations);
});

describe('CardFooter', () => {
  it('renders the stored counters and adjusts the upvote count by exactly one', () => {
    const { container } = render(<Harness />);

    expect(readCount(container, 'appCard-upvoteCount')).toBe('5');
    expect(readCount(container, 'appCard-downvoteCount')).toBe('1');
    expect(readCount(container, 'appCard-commentCount')).toBe('2');
    expect(readCount(container, 'appCard-impressionCount')).toBe('11');

    fireEvent.click(byCy(container, 'appCard-upvote'));

    expect(readCount(container, 'appCard-upvoteCount')).toBe('6');
    expect(readCount(container, 'appCard-downvoteCount')).toBe('1');
  });

  it('moves an upvote to a downvote without double counting', () => {
    const { container } = render(<Harness />);

    fireEvent.click(byCy(container, 'appCard-upvote'));
    fireEvent.click(byCy(container, 'appCard-downvote'));

    expect(readCount(container, 'appCard-upvoteCount')).toBe('5');
    expect(readCount(container, 'appCard-downvoteCount')).toBe('2');
    expect(byCy(container, 'appCard-downvote').getAttribute('aria-pressed')).toBe('true');
    expect(byCy(container, 'appCard-upvote').getAttribute('aria-pressed')).toBe('false');
  });

  it('toggles the bookmark affordance', () => {
    const { container } = render(<Harness />);
    const bookmark = byCy(container, 'appCard-bookmark');

    expect(bookmark.getAttribute('aria-pressed')).toBe('false');
    expect(bookmark.getAttribute('aria-label')).toBe('Bookmark');

    fireEvent.click(bookmark);

    expect(bookmark.getAttribute('aria-pressed')).toBe('true');
    expect(bookmark.getAttribute('aria-label')).toBe('Remove bookmark');
  });

  it('adds a local comment in the drawer and increments the rendered count', async () => {
    const { container } = render(<Harness />);

    expect(readCount(container, 'appCard-commentCount')).toBe('2');

    fireEvent.click(byCy(container, 'appCard-commentsToggle'));

    const drawer = await screen.findByRole('dialog');
    expect(within(drawer).getByText('No comments yet')).toBeTruthy();

    fireEvent.change(within(drawer).getByLabelText('Write a comment'), { target: { value: 'Looks great' } });
    fireEvent.click(within(drawer).getByText('Post comment'));

    expect(within(drawer).getByText('Looks great')).toBeTruthy();
    expect(within(drawer).queryByText('No comments yet')).toBeNull();
    expect(readCount(container, 'appCard-commentCount')).toBe('3');
    expect(requestMock).not.toHaveBeenCalled();
  });

  it('copies the canonical card url', async () => {
    const { container } = render(<Harness />);

    fireEvent.click(byCy(container, 'appCard-copyLink'));

    await waitFor(() => expect(writeTextMock).toHaveBeenCalledWith(`${window.location.origin}/app-card/7`));
    expect(writeTextMock).toHaveBeenCalledTimes(1);
  });

  it('opens the impressions explainer modal', async () => {
    const { container } = render(<Harness />);

    fireEvent.click(byCy(container, 'appCard-impressions'));

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('What views mean')).toBeTruthy();
    expect(within(dialog).getByText('Each card counts one view per session. Views stay local in this phase.')).toBeTruthy();
    expect(readCount(container, 'appCard-impressionCount')).toBe('11');
  });

  it('labels every control through i18n keys instead of hardcoded strings', () => {
    const { container } = render(<Harness />);

    expect(byCy(container, 'appCard-upvote').getAttribute('aria-label')).toBe('Upvote');
    expect(byCy(container, 'appCard-downvote').getAttribute('aria-label')).toBe('Downvote');
    expect(byCy(container, 'appCard-commentsToggle').getAttribute('aria-label')).toBe('Comments');
    expect(byCy(container, 'appCard-copyLink').getAttribute('aria-label')).toBe('Copy link');
    expect(byCy(container, 'appCard-impressions').getAttribute('aria-label')).toBe('Views');
  });
});
