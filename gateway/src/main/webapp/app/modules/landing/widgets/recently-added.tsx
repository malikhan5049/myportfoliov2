import React from 'react';
import { translate } from 'react-jhipster';
import dayjs from 'dayjs';

import type { WidgetBodyProps } from './types';

const MAX_ITEMS = 5;

const addedAt = (card: WidgetBodyProps['cards'][number]): number => (card.addedDate ? dayjs(card.addedDate).valueOf() : 0);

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
          <a className="landing-widget-link" href={card.targetUrl || '#'} target="_blank" rel="noopener noreferrer">
            {card.title}
          </a>
          {card.addedDate ? (
            <span className="landing-widget-meta">{translate('landing.card.addedOn', { date: dayjs(card.addedDate).format('L') })}</span>
          ) : null}
        </li>
      ))}
    </ul>
  );
}
