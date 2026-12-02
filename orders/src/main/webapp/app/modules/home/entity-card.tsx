import React from 'react';
import { Link } from 'react-router';

import './entity-card.scss';

export interface EntityCardProps {
  title: string;
  href: string;
  meta?: React.ReactNode;
  pills?: string[];
  accent?: 'primary' | 'success';
}

/**
 * Read-only preview card for an orders entity. The whole card is a single link so it
 * exposes exactly one focus target and holds no nested interactive controls.
 */
export const EntityCard = ({ title, href, meta, pills = [], accent = 'primary' }: EntityCardProps) => (
  <article className={`entity-card entity-card--${accent}`}>
    <Link className="entity-card-link" to={href}>
      <h3 className="entity-card-title">{title}</h3>
      {meta != null ? <p className="entity-card-meta">{meta}</p> : null}
      {pills.length > 0 ? (
        <ul className="entity-card-pills">
          {pills.map((pill, index) => (
            <li className="entity-card-pill" key={`${pill}-${index}`}>
              #{pill}
            </li>
          ))}
        </ul>
      ) : null}
    </Link>
  </article>
);

export default EntityCard;
