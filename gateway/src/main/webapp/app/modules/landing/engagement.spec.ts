import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';

const { requestMock } = vi.hoisted(() => ({ requestMock: vi.fn() }));

vi.mock('axios', () => ({
  default: { get: requestMock, post: requestMock, put: requestMock, patch: requestMock, delete: requestMock },
}));

const writeTextMock = vi.fn(() => Promise.resolve());

import { engagementStorageKey, impressionsStorageKey, listBookmarkedCardIds, useEngagement, type EngagementCounts } from './engagement';

const cardId = '7';
const initial: EngagementCounts = { upvotes: 5, downvotes: 1, commentCount: 2, impressions: 10 };

beforeEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
  requestMock.mockClear();
  writeTextMock.mockClear();
  Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: writeTextMock } });
});

describe('useEngagement', () => {
  it('seeds the counts from the stored card counters', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    expect(result.current.upvotes).toBe(5);
    expect(result.current.downvotes).toBe(1);
    expect(result.current.commentCount).toBe(2);
    expect(result.current.vote).toBeNull();
    expect(result.current.bookmarked).toBe(false);
    expect(result.current.comments).toEqual([]);
  });

  it('upvotes optimistically by exactly one and toggles back to the baseline', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    act(() => result.current.toggleUp());

    expect(result.current.vote).toBe('up');
    expect(result.current.upvotes).toBe(6);
    expect(result.current.downvotes).toBe(1);

    act(() => result.current.toggleUp());

    expect(result.current.vote).toBeNull();
    expect(result.current.upvotes).toBe(5);
    expect(result.current.downvotes).toBe(1);
  });

  it('keeps upvote and downvote mutually exclusive', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    act(() => result.current.toggleUp());
    act(() => result.current.toggleDown());

    expect(result.current.vote).toBe('down');
    expect(result.current.upvotes).toBe(5);
    expect(result.current.downvotes).toBe(2);

    act(() => result.current.toggleUp());

    expect(result.current.vote).toBe('up');
    expect(result.current.upvotes).toBe(6);
    expect(result.current.downvotes).toBe(1);

    act(() => result.current.toggleDown());
    act(() => result.current.toggleDown());

    expect(result.current.vote).toBeNull();
    expect(result.current.upvotes).toBe(5);
    expect(result.current.downvotes).toBe(1);
  });

  it('persists the vote and the bookmark across a remount through localStorage', () => {
    const first = renderHook(() => useEngagement(cardId, initial));

    act(() => first.result.current.toggleUp());
    act(() => first.result.current.toggleBookmark());

    expect(first.result.current.bookmarked).toBe(true);
    first.unmount();

    const stored = window.localStorage.getItem(engagementStorageKey(cardId));
    expect(stored).not.toBeNull();
    expect(stored).toContain('"bookmarked":true');
    expect(stored).toContain('"vote":"up"');

    const second = renderHook(() => useEngagement(cardId, initial));

    expect(second.result.current.bookmarked).toBe(true);
    expect(second.result.current.vote).toBe('up');
    expect(second.result.current.upvotes).toBe(6);

    act(() => second.result.current.toggleBookmark());

    expect(second.result.current.bookmarked).toBe(false);
  });

  it('counts an impression once per card per session', () => {
    const first = renderHook(() => useEngagement(cardId, initial));
    expect(first.result.current.impressions).toBe(11);
    expect(window.sessionStorage.getItem(impressionsStorageKey(cardId))).toBe('1');

    const remount = renderHook(() => useEngagement(cardId, initial));
    expect(remount.result.current.impressions).toBe(11);

    // A different card keeps its own counter, still exactly one impression.
    const sibling = renderHook(() => useEngagement('8', initial));
    expect(sibling.result.current.impressions).toBe(11);

    // A new session counts the card again instead of replaying the previous session's view.
    window.sessionStorage.clear();
    const nextSession = renderHook(() => useEngagement(cardId, { ...initial, impressions: 20 }));
    expect(nextSession.result.current.impressions).toBe(21);
  });

  it('keeps comments in the hook state and bumps the comment count', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    act(() => result.current.addComment('  Looks great  '));

    expect(result.current.comments).toEqual(['Looks great']);
    expect(result.current.commentCount).toBe(3);

    act(() => result.current.addComment('   '));

    expect(result.current.comments).toEqual(['Looks great']);
    expect(result.current.commentCount).toBe(3);

    // The drawer is session-only: a remount starts empty while the count delta is an overlay.
    const remount = renderHook(() => useEngagement(cardId, initial));
    expect(remount.result.current.comments).toEqual([]);
    expect(remount.result.current.commentCount).toBe(3);
  });

  it('copies the canonical card url with the clipboard api', async () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    await act(async () => {
      await result.current.copyLink();
    });

    expect(writeTextMock).toHaveBeenCalledTimes(1);
    expect(writeTextMock).toHaveBeenCalledWith(`${window.location.origin}/app-card/${cardId}`);
  });

  it('reports clipboard success and failure instead of throwing', async () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    await act(async () => {
      await expect(result.current.copyLink()).resolves.toBe(true);
    });

    writeTextMock.mockRejectedValueOnce(new Error('permission denied'));

    await act(async () => {
      await expect(result.current.copyLink()).resolves.toBe(false);
    });

    // No clipboard API at all (insecure context, older browser) is a failure, not a silent success.
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: undefined });

    await act(async () => {
      await expect(result.current.copyLink()).resolves.toBe(false);
    });
  });

  it('persists the overlay from an effect after a toggle, and not on mount', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    // Reading the overlay must not write one back: a card nobody engaged with owns no storage entry.
    expect(window.localStorage.getItem(engagementStorageKey(cardId))).toBeNull();

    act(() => result.current.toggleBookmark());

    expect(window.localStorage.getItem(engagementStorageKey(cardId))).toContain('"bookmarked":true');

    act(() => result.current.toggleUp());

    const stored = window.localStorage.getItem(engagementStorageKey(cardId));
    expect(stored).toContain('"bookmarked":true');
    expect(stored).toContain('"vote":"up"');
  });

  it('never writes the previous card overlay into the next card key', () => {
    window.localStorage.setItem(engagementStorageKey('7'), JSON.stringify({ version: 1, bookmarked: true, upvotes: 2 }));

    const { result, rerender } = renderHook(({ id }: { id: string }) => useEngagement(id, initial), {
      initialProps: { id: '7' },
    });

    expect(result.current.bookmarked).toBe(true);

    rerender({ id: '8' });

    expect(result.current.bookmarked).toBe(false);
    expect(window.localStorage.getItem(engagementStorageKey('8'))).toBeNull();
    // The source card's overlay is left untouched by the switch.
    expect(window.localStorage.getItem(engagementStorageKey('7'))).toContain('"bookmarked":true');
  });

  it('records that the impressions explainer was opened for this session', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    act(() => result.current.explainImpressions());

    expect(window.sessionStorage.getItem('portfolio-engagement-v1:explainer:7')).toBe('1');
  });

  it('falls back to the stored baseline when the overlay is corrupted or from another version', () => {
    window.localStorage.setItem(engagementStorageKey(cardId), '{not json');

    const corrupted = renderHook(() => useEngagement(cardId, initial));
    expect(corrupted.result.current.upvotes).toBe(5);
    expect(corrupted.result.current.bookmarked).toBe(false);

    window.localStorage.setItem(engagementStorageKey(cardId), JSON.stringify({ version: 0, upvotes: 40 }));

    const stale = renderHook(() => useEngagement(cardId, initial));
    expect(stale.result.current.upvotes).toBe(5);
  });

  it('never talks to the api', () => {
    const { result } = renderHook(() => useEngagement(cardId, initial));

    act(() => {
      result.current.toggleUp();
      result.current.toggleDown();
      result.current.toggleBookmark();
      result.current.addComment('local only');
      result.current.explainImpressions();
    });

    expect(requestMock).not.toHaveBeenCalled();
  });
});

describe('listBookmarkedCardIds', () => {
  it('skips a corrupt overlay instead of aborting the whole scan', () => {
    window.localStorage.setItem(engagementStorageKey('7'), JSON.stringify({ version: 1, bookmarked: true }));
    window.localStorage.setItem(engagementStorageKey('8'), '{not json');
    window.localStorage.setItem(engagementStorageKey('9'), JSON.stringify({ version: 1, bookmarked: true }));

    expect(listBookmarkedCardIds()).toEqual(['7', '9']);
  });

  it('sorts the ids deterministically and ignores cards that are not bookmarked', () => {
    for (const id of ['10', '2', '1']) {
      window.localStorage.setItem(engagementStorageKey(id), JSON.stringify({ version: 1, bookmarked: true }));
    }
    window.localStorage.setItem(engagementStorageKey('3'), JSON.stringify({ version: 1, bookmarked: false }));

    expect(listBookmarkedCardIds()).toEqual(['1', '2', '10']);
  });
});
