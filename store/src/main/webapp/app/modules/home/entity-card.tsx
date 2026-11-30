import React from 'react';
import { Link } from 'react-router';

import './entity-card.scss';

export interface EntityCardProps {
  title: string;
  href: string;
  meta?: React.ReactNode;
  imageSrc?: string;
  /**
   * Part of the card contract for callers, but product thumbnails are decorative:
   * the rendered image always uses an empty `alt` because the title names it.
   */
  imageAlt?: string;
  accent?: 'primary' | 'success';
}

/**
 * Read-only preview card for a store entity. The whole card is a single link so it
 * exposes exactly one focus target and holds no nested interactive controls.
 */
export const EntityCard = ({ title, href, meta, imageSrc, accent = 'success' }: EntityCardProps) => (
  <article className={`entity-card entity-card--${accent}`}>
    <Link className="entity-card-link" to={href}>
      {imageSrc ? (
        <img className="entity-card-image" src={imageSrc} alt="" loading="lazy" />
      ) : (
        <div className="entity-card-image-placeholder" aria-hidden="true" />
      )}
      <div className="entity-card-body">
        <h3 className="entity-card-title">{title}</h3>
        {meta != null ? <p className="entity-card-meta">{meta}</p> : null}
      </div>
    </Link>
  </article>
);

export default EntityCard;
