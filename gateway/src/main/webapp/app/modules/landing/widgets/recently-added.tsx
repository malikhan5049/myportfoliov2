import React from 'react';
import { translate } from 'react-jhipster';
import dayjs from 'dayjs';
import { Link } from 'react-router';

import type { WidgetBodyProps } from './types';

const MAX_ITEMS = 5;

const addedAt = (card: WidgetBodyProps['cards'][number]): number => (card.addedDate ? dayjs(card.addedDate).valueOf() : 0);

/**
 * External targets open in a new tab and must be absolute (R6/R7); a relative one would resolve against the
 * gateway and pretend to be an in-app route.
 */
const externalHref = (target?: string): string => {
  if (!target) {
    return '#';
  }
  if (/^https?:\/\//i.test(target)) {
    return target;
  }
  try {
    return new URL(target, window.location.origin).href;
  } catch {
    return '#';
  }
};

/** The newest services in the catalog, newest first. */
export default function RecentlyAddedWidget({ cards }: WidgetBodyProps) {
  const recent = [...cards].sort((left, right) => addedAt(right) - addedAt(left)).slice(0, MAX_ITEMS);

  if (recent.length === 0) {
    return <p className="landing-widget-empty">{translate('landing.widget.recentlyAddedEmpty')}</p>;
  }

  return (
    <ul className="landing-widget-list">
      {recent.map(card => (
        <li className="landing-widget-list-item" key={card.id}>
          {card.internal ? (
            // Internal services are gateway routes: navigate in-app instead of opening a new tab (R6/R7).
            <Link className="landing-widget-link" to={card.targetUrl || '/'} data-cy="landingWidgetInternalLink">
              {card.title}
            </Link>
          ) : (
            <a
              className="landing-widget-link"
              href={externalHref(card.targetUrl)}
              target="_blank"
              rel="noopener noreferrer"
              data-cy="landingWidgetExternalLink"
            >
              {card.title}
            </a>
          )}
          {card.addedDate ? (
            <span className="landing-widget-meta">{translate('landing.card.addedOn', { date: dayjs(card.addedDate).format('L') })}</span>
          ) : null}
        </li>
      ))}
    </ul>
  );
}
