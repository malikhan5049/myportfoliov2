import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

/** Aggregate counters stored on the card; the UI never sends deltas back to the server. */
export type EngagementCounts = {
  upvotes: number;
  downvotes: number;
  commentCount: number;
  impressions: number;
};

export type EngagementVote = 'up' | 'down';

export type EngagementState = EngagementCounts & {
  vote: EngagementVote | null;
  bookmarked: boolean;
  comments: string[];
  toggleUp(): void;
  toggleDown(): void;
  toggleBookmark(): void;
  addComment(text: string): void;
  /**
   * Copies the canonical card url. Resolves `true` only when the clipboard actually accepted the write,
   * so callers can report a failure instead of a false "copied" confirmation.
   */
  copyLink(): Promise<boolean>;
  explainImpressions(): void;
};

/** Bump the version when the overlay shape changes; older keys are then ignored, not migrated. */
export const ENGAGEMENT_STORAGE_VERSION = 1;

export const ENGAGEMENT_STORAGE_PREFIX = `portfolio-engagement-v${ENGAGEMENT_STORAGE_VERSION}`;

/** Key of the per-card delta overlay (`localStorage`, survives reloads). */
export const engagementStorageKey = (cardId: string) => `${ENGAGEMENT_STORAGE_PREFIX}:${cardId}`;

/** Key of the once-per-session impression marker (`sessionStorage`, survives reloads in the tab). */
export const impressionsStorageKey = (cardId: string) => `${ENGAGEMENT_STORAGE_PREFIX}:impressions:${cardId}`;

/** Key of the "explainer already shown" marker (`sessionStorage`). */
export const explainerStorageKey = (cardId: string) => `${ENGAGEMENT_STORAGE_PREFIX}:explainer:${cardId}`;

/** Per-card view of the user deltas layered on top of the card's stored counters. */
export type EngagementOverlay = {
  version: number;
  vote: EngagementVote | null;
  bookmarked: boolean;
  upvotes: number;
  downvotes: number;
  commentCount: number;
};

/**
 * Overlay paired with the card it was read for. Keeping both in one state value means the persistence
 * effect can never write the previous card's deltas under the next card's key.
 */
type OverlayState = { cardId: string; overlay: EngagementOverlay };

/** Structural comparison: a value equal to what storage already holds needs no write. */
const isSameOverlay = (left: EngagementOverlay, right: EngagementOverlay): boolean =>
  left.version === right.version &&
  left.vote === right.vote &&
  left.bookmarked === right.bookmarked &&
  left.upvotes === right.upvotes &&
  left.downvotes === right.downvotes &&
  left.commentCount === right.commentCount;

/**
 * Shareable location of a card inside the gateway. The generated entity detail route is the only stable
 * per-card address in this build, so the copy-link action points there instead of the feed itself.
 */
export const canonicalCardUrl = (cardId: string): string => `${window.location.origin}/app-card/${cardId}`;

const emptyOverlay = (): EngagementOverlay => ({
  version: ENGAGEMENT_STORAGE_VERSION,
  vote: null,
  bookmarked: false,
  upvotes: 0,
  downvotes: 0,
  commentCount: 0,
});

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null;

const toDelta = (value: unknown): number => (typeof value === 'number' && Number.isFinite(value) ? value : 0);

const readOverlay = (cardId: string): EngagementOverlay => {
  try {
    const raw = window.localStorage.getItem(engagementStorageKey(cardId));
    if (!raw) {
      return emptyOverlay();
    }

    const parsed: unknown = JSON.parse(raw);
    if (!isRecord(parsed) || parsed.version !== ENGAGEMENT_STORAGE_VERSION) {
      return emptyOverlay();
    }

    const vote = parsed.vote === 'up' || parsed.vote === 'down' ? parsed.vote : null;

    return {
      version: ENGAGEMENT_STORAGE_VERSION,
      vote,
      bookmarked: parsed.bookmarked === true,
      upvotes: toDelta(parsed.upvotes),
      downvotes: toDelta(parsed.downvotes),
      commentCount: toDelta(parsed.commentCount),
    };
  } catch {
    // Storage can be unavailable (private mode/quota) or hold a corrupt payload; the baseline still renders.
    return emptyOverlay();
  }
};

const writeOverlay = (cardId: string, overlay: EngagementOverlay) => {
  try {
    window.localStorage.setItem(engagementStorageKey(cardId), JSON.stringify(overlay));
    // Deferred so subscribers re-reading storage never run inside the commit that produced the write.
    setTimeout(notifyBookmarksChanged, 0);
  } catch {
    // Optimistic UI keeps working for this session even when the delta cannot be persisted.
  }
};

/** Event fired after an overlay write; widgets that read bookmarks re-read the ids on it. */
export const BOOKMARKS_CHANGED_EVENT = 'portfolio-bookmarks-changed';

/** Subscribes to overlay changes; returns the unsubscribe function. */
export const subscribeBookmarks = (listener: () => void): (() => void) => {
  window.addEventListener(BOOKMARKS_CHANGED_EVENT, listener);
  return () => window.removeEventListener(BOOKMARKS_CHANGED_EVENT, listener);
};

const notifyBookmarksChanged = () => {
  try {
    window.dispatchEvent(new Event(BOOKMARKS_CHANGED_EVENT));
  } catch {
    // Without a usable event target the subscribing widgets simply keep their last render.
  }
};

/**
 * Ids of every bookmarked service, read from the engagement overlays. Used by the Bookmarks widget:
 * storage is the only place bookmarks live in this phase, so the widget must not invent another source.
 * The result is sorted so the widget's order never depends on `localStorage` iteration order.
 */
export const listBookmarkedCardIds = (): string[] => {
  try {
    const storage = window.localStorage;
    const prefix = `${ENGAGEMENT_STORAGE_PREFIX}:`;
    const ids: string[] = [];

    for (let index = 0; index < storage.length; index += 1) {
      const key = storage.key(index);
      if (!key?.startsWith(prefix)) {
        continue;
      }
      const cardId = key.slice(prefix.length);
      if (!cardId) {
        continue;
      }
      // One corrupt overlay must not hide every other bookmark: skip the entry and keep scanning.
      let parsed: unknown;
      try {
        parsed = JSON.parse(storage.getItem(key) ?? 'null');
      } catch {
        continue;
      }
      if (isRecord(parsed) && parsed.bookmarked === true) {
        ids.push(cardId);
      }
    }

    return ids.sort((left, right) => left.localeCompare(right, undefined, { numeric: true }));
  } catch {
    return [];
  }
};

const hasCountedImpression = (cardId: string): boolean => {
  try {
    return window.sessionStorage.getItem(impressionsStorageKey(cardId)) === '1';
  } catch {
    return false;
  }
};

const markImpression = (cardId: string) => {
  try {
    window.sessionStorage.setItem(impressionsStorageKey(cardId), '1');
  } catch {
    // Without sessionStorage the impression is simply not remembered; the read must not throw.
  }
};

/**
 * Applies a vote target to the overlay. Voting is mutually exclusive: switching sides withdraws the
 * previous vote and adds the new one, so every transition moves each counter by exactly one.
 */
const applyVote = (overlay: EngagementOverlay, target: EngagementVote): EngagementOverlay => {
  if (overlay.vote === target) {
    return target === 'up'
      ? { ...overlay, vote: null, upvotes: overlay.upvotes - 1 }
      : { ...overlay, vote: null, downvotes: overlay.downvotes - 1 };
  }

  if (target === 'up') {
    return {
      ...overlay,
      vote: 'up',
      upvotes: overlay.upvotes + 1,
      downvotes: overlay.vote === 'down' ? overlay.downvotes - 1 : overlay.downvotes,
    };
  }

  return {
    ...overlay,
    vote: 'down',
    downvotes: overlay.downvotes + 1,
    upvotes: overlay.vote === 'up' ? overlay.upvotes - 1 : overlay.upvotes,
  };
};

/**
 * Local/optimistic engagement for one card.
 *
 * Phase 1 keeps engagement on the client: user deltas live in a versioned `localStorage` overlay keyed by
 * the card id, the card's stored counters stay the baseline, and nothing is written back to the API.
 * Comments are session-only state (the drawer is not persisted), while the comment count delta is part of
 * the overlay like the vote deltas.
 */
export function useEngagement(cardId: string, initial: EngagementCounts): EngagementState {
  const [overlayState, setOverlayState] = useState<OverlayState>(() => ({ cardId, overlay: readOverlay(cardId) }));
  const [comments, setComments] = useState<string[]>([]);
  const [impressionCounted, setImpressionCounted] = useState<boolean>(() => hasCountedImpression(cardId));
  /** The overlay storage already holds; `null` until the first commit proves what was loaded. */
  const persistedOverlayRef = useRef<EngagementOverlay | null>(null);

  useEffect(() => {
    // Re-key the local state when the hook is reused for another card, then count one impression per
    // card per session - a remount inside the same session must not add a second view.
    const stored = readOverlay(cardId);
    setOverlayState({ cardId, overlay: stored });
    persistedOverlayRef.current = stored;
    setComments([]);

    if (!hasCountedImpression(cardId)) {
      markImpression(cardId);
    }
    setImpressionCounted(true);
  }, [cardId]);

  /** Pure state transition only: persisting from here would be a side effect inside a React updater. */
  const update = useCallback((mutate: (current: EngagementOverlay) => EngagementOverlay) => {
    setOverlayState(current => ({ cardId: current.cardId, overlay: mutate(current.overlay) }));
  }, []);

  useEffect(() => {
    // Persistence belongs in an effect: it must see the committed overlay, once per real change.
    if (overlayState.cardId !== cardId) {
      // One render after a card switch still carries the previous card's overlay; never persist that.
      return;
    }

    const persisted = persistedOverlayRef.current;
    if (!persisted) {
      persistedOverlayRef.current = overlayState.overlay;
      return;
    }
    if (isSameOverlay(persisted, overlayState.overlay)) {
      // Reading a card's overlay must not create a storage entry for it.
      return;
    }

    persistedOverlayRef.current = overlayState.overlay;
    writeOverlay(cardId, overlayState.overlay);
  }, [cardId, overlayState]);

  const { overlay } = overlayState;

  const { upvotes, downvotes, commentCount, impressions } = initial;

  return useMemo<EngagementState>(
    () => ({
      upvotes: Math.max(0, upvotes + overlay.upvotes),
      downvotes: Math.max(0, downvotes + overlay.downvotes),
      commentCount: Math.max(0, commentCount + overlay.commentCount),
      impressions: Math.max(0, impressions + (impressionCounted ? 1 : 0)),
      vote: overlay.vote,
      bookmarked: overlay.bookmarked,
      comments,
      toggleUp() {
        update(current => applyVote(current, 'up'));
      },
      toggleDown() {
        update(current => applyVote(current, 'down'));
      },
      toggleBookmark() {
        update(current => ({ ...current, bookmarked: !current.bookmarked }));
      },
      addComment(text: string) {
        const trimmed = text.trim();
        if (!trimmed) {
          return;
        }
        setComments(current => [...current, trimmed]);
        update(current => ({ ...current, commentCount: current.commentCount + 1 }));
      },
      async copyLink() {
        const clipboard = typeof navigator === 'undefined' ? undefined : navigator.clipboard;
        if (!clipboard?.writeText) {
          return false;
        }
        try {
          await clipboard.writeText(canonicalCardUrl(cardId));
          return true;
        } catch {
          // A denied permission or an insecure context must be reportable, not a silent success.
          return false;
        }
      },
      explainImpressions() {
        try {
          window.sessionStorage.setItem(explainerStorageKey(cardId), '1');
        } catch {
          // A missing explainer marker is cosmetic: the modal still opens from the footer.
        }
      },
    }),
    [upvotes, downvotes, commentCount, impressions, overlay, impressionCounted, comments, update, cardId],
  );
}
