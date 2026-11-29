import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { loadLandingMenuLinks, type LandingMenuLink } from './load-landing-menu-links';

/** An admin-defined kebab entry stored as JSON on an external app card. */
export type CardMenuLink = { label: string; url: string };

/**
 * Parses `IAppCard.menuLinks` defensively: a malformed blob, a non-array or entries without a usable
 * label/url contribute no links instead of breaking the card.
 */
export const parseMenuLinks = (menuLinks?: string | null): CardMenuLink[] => {
  if (!menuLinks) {
    return [];
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(menuLinks);
  } catch {
    return [];
  }

  if (!Array.isArray(parsed)) {
    return [];
  }

  return parsed.reduce<CardMenuLink[]>((links, entry) => {
    if (!entry || typeof entry !== 'object') {
      return links;
    }
    const { label, url } = entry as { label?: unknown; url?: unknown };
    if (typeof label === 'string' && label.trim() && typeof url === 'string' && url.trim()) {
      links.push({ label, url });
    }
    return links;
  }, []);
};

export interface CardMenuProps {
  card: IAppCard;
}

/**
 * Kebab menu of a service card.
 *
 * Internal cards contribute their links through module federation (`<serviceKey>/landing-menu-links`) and
 * render them as client-side routes; external cards render the admin-defined `menuLinks` as external
 * anchors. A remote that fails to load - or an unparsable `menuLinks` blob - leaves an empty, still usable
 * menu: the catalog must not depend on a single service being up.
 */
export function CardMenu({ card }: CardMenuProps) {
  const [open, setOpen] = useState(false);
  const [remoteLinks, setRemoteLinks] = useState<LandingMenuLink[]>([]);

  const isInternal = Boolean(card.internal);
  const serviceKey = card.serviceKey ?? undefined;

  useEffect(() => {
    if (!isInternal || !serviceKey) {
      setRemoteLinks([]);
      return undefined;
    }

    let active = true;
    loadLandingMenuLinks(serviceKey)
      .then(links => {
        if (active) {
          setRemoteLinks(Array.isArray(links) ? links : []);
        }
      })
      .catch(() => {
        if (active) {
          setRemoteLinks([]);
        }
      });

    return () => {
      active = false;
    };
  }, [isInternal, serviceKey]);

  const internalLinks = isInternal && serviceKey ? remoteLinks : [];
  const externalLinks = useMemo(() => (isInternal ? [] : parseMenuLinks(card.menuLinks)), [isInternal, card.menuLinks]);
  const linkCount = internalLinks.length + externalLinks.length;

  return (
    <div className={`card-menu${open ? ' card-menu--open' : ''}`}>
      <button
        type="button"
        className="card-menu-toggle"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={translate('landing.card.menuLinks')}
        title={translate('landing.card.menuLinks')}
        data-cy="appCard-menuToggle"
        onClick={() => setOpen(current => !current)}
      >
        <FontAwesomeIcon icon="ellipsis-v" aria-hidden="true" />
      </button>
      {open ? (
        linkCount === 0 ? (
          <p className="card-menu-empty" role="status" data-cy="appCard-menuEmpty">
            {translate('landing.card.noMenuLinks')}
          </p>
        ) : (
          <ul className="card-menu-list" role="menu" data-cy="appCard-menuList">
            {internalLinks.map(link => (
              <li role="none" key={link.id}>
                <Link className="card-menu-link" role="menuitem" to={link.to} data-label-key={link.labelKey} onClick={() => setOpen(false)}>
                  {link.icon ? <FontAwesomeIcon icon={link.icon} aria-hidden="true" /> : null}
                  <Translate contentKey={link.labelKey}>{link.labelKey}</Translate>
                </Link>
              </li>
            ))}
            {externalLinks.map(link => (
              <li role="none" key={link.url}>
                <a className="card-menu-link" role="menuitem" href={link.url} target="_blank" rel="noopener noreferrer">
                  {link.label}
                </a>
              </li>
            ))}
          </ul>
        )
      ) : null}
    </div>
  );
}

export default CardMenu;
