import React, { useEffect, useState } from 'react';
import { translate } from 'react-jhipster';
import { Link } from 'react-router';

import { listBookmarkedCardIds, subscribeBookmarks } from '../engagement';

import type { WidgetBodyProps } from './types';

/** The services the user bookmarked, resolved against the loaded feed when possible. */
export default function BookmarksWidget({ cards }: WidgetBodyProps) {
  const [ids, setIds] = useState<string[]>(() => listBookmarkedCardIds());

  useEffect(() => {
    // Bookmarks live in the per-card overlays: re-read when one is written here, or from another tab.
    const refresh = () => setIds(listBookmarkedCardIds());
    refresh();
    const unsubscribe = subscribeBookmarks(refresh);
    window.addEventListener('storage', refresh);
    return () => {
      unsubscribe();
      window.removeEventListener('storage', refresh);
    };
  }, []);

  const byId = new Map(cards.map(card => [String(card.id), card]));

  if (ids.length === 0) {
    return <p className="landing-widget-empty">{translate('landing.widget.bookmarksEmpty')}</p>;
  }

  return (
    <ul className="landing-widget-list">
      {ids.map(id => {
        const card = byId.get(id);
        return (
          <li className="landing-widget-list-item" key={id}>
            <Link className="landing-widget-link" to={`/app-card/${id}`}>
              {card?.title ?? translate('landing.widget.bookmarksCard', { id })}
            </Link>
            {card?.classification ? <span className="landing-widget-meta">{card.classification}</span> : null}
          </li>
        );
      })}
    </ul>
  );
}
