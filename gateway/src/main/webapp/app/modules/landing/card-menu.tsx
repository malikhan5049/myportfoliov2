import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import { Dropdown } from 'react-bootstrap';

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

/**
 * Keeps the links that carry no authority gate plus the ones whose required authorities intersect the
 * user's. An ungated link is visible to everyone; an empty/missing `authorities` list hides gated links.
 */
export const filterLinksForAuthorities = <T extends { authorities?: string[] }>(links: T[], authorities?: string[]): T[] => {
  const held = authorities ?? [];
  return links.filter(link => !link.authorities?.length || link.authorities.some(authority => held.includes(authority)));
};

export interface CardMenuProps {
  card: IAppCard;
  /** Current user's authorities, used to filter internal federation links. External links are not filtered. */
  authorities?: string[];
}

/**
 * Kebab menu of a service card.
 *
 * Internal cards contribute their links through module federation (`<serviceKey>/landing-menu-links`) and
 * render them as client-side routes; external cards render the admin-defined `menuLinks` as external
 * anchors. A remote that fails to load - or an unparsable `menuLinks` blob - leaves an empty, still usable
 * menu: the catalog must not depend on a single service being up.
 *
 * The disclosure itself is react-bootstrap's `Dropdown`: it owns `aria-expanded`, outside-click, Escape
 * and Tab-away dismissal plus ArrowUp/ArrowDown roving focus over `.dropdown-item` elements, so no
 * hand-rolled `role="menu"` ships without the matching keyboard contract.
 */
export function CardMenu({ card, authorities }: CardMenuProps) {
  const [open, setOpen] = useState(false);
  const [remoteLinks, setRemoteLinks] = useState<LandingMenuLink[]>([]);
  const toggleRef = useRef<HTMLButtonElement>(null);
  const navigate = useNavigate();

  const isInternal = Boolean(card.internal);
  const serviceKey = card.serviceKey ?? undefined;

  useEffect(() => {
    // Drop the previous service's links before the next load, otherwise switching `serviceKey` shows a
    // stale menu until the new remote resolves.
    setRemoteLinks([]);

    if (!isInternal || !serviceKey) {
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
  const visibleInternalLinks = useMemo(() => filterLinksForAuthorities(internalLinks, authorities), [internalLinks, authorities]);
  const externalLinks = useMemo(() => (isInternal ? [] : parseMenuLinks(card.menuLinks)), [isInternal, card.menuLinks]);
  const linkCount = visibleInternalLinks.length + externalLinks.length;

  const menuLabel = translate('landing.card.menuLinks');

  /**
   * `Dropdown.Item` is typed as `React.HTMLAttributes<HTMLElement>`, so the polymorphic `as={Link}` +
   * `to` combination cannot typecheck without a cast (forbidden in this repo). Keeping the anchor and
   * routing through `navigate` preserves client-side navigation, the exact `href`, and modifier-click
   * "open in new tab" behaviour.
   */
  const handleInternalClick = (to: string) => (event: React.MouseEvent<HTMLElement>) => {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
      return;
    }
    event.preventDefault();
    setOpen(false);
    navigate(to);
  };

  /**
   * Escape is handled here as well as in `@restart/ui` so the dismissal does not depend on the library's
   * document-level listener (which neither fires deterministically under jsdom nor restores focus), and so
   * focus returns to the toggle instead of dropping to the top of the document.
   */
  const handleMenuKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key !== 'Escape') {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    setOpen(false);
    toggleRef.current?.focus();
  };

  return (
    <Dropdown
      className={`card-menu${open ? ' card-menu--open' : ''}`}
      align="end"
      show={open}
      onToggle={nextShow => setOpen(Boolean(nextShow))}
    >
      <Dropdown.Toggle
        ref={toggleRef}
        id={`card-menu-toggle-${card.id ?? 'unknown'}`}
        className="card-menu-toggle"
        aria-haspopup="menu"
        aria-label={menuLabel}
        title={menuLabel}
        data-cy="appCard-menuToggle"
      >
        <FontAwesomeIcon icon="ellipsis-v" aria-hidden="true" />
      </Dropdown.Toggle>
      <Dropdown.Menu
        className="card-menu-list"
        // The item count is unbounded - a service exposes as many landing links as it likes (mfg ships
        // seven today) - so an uncapped popover grows one row per link, paints past the bottom of the
        // viewport and leaves the tail of the list unreachable. Capping against the viewport and
        // scrolling moves that overflow inside the menu; `overscroll-behavior` keeps a scroll that
        // reaches either end from scrolling the page behind it. Same approach as the header Entities
        // dropdown; the popover surface/positioning stay in `app-card.scss`.
        style={{ maxHeight: '80vh', overflowY: 'auto', overscrollBehavior: 'contain' }}
        // An empty catalog contributes no `menuitem`: `role="menu"` would then have an invalid child
        // (`aria-required-children`), so the empty state renders as a plain status region instead.
        role={linkCount ? 'menu' : undefined}
        data-cy="appCard-menuList"
        onKeyDown={handleMenuKeyDown}
      >
        {linkCount === 0 ? (
          <p className="card-menu-empty" role="status" data-cy="appCard-menuEmpty">
            {translate('landing.card.noMenuLinks')}
          </p>
        ) : (
          <>
            {visibleInternalLinks.map(link => (
              <Dropdown.Item
                key={link.id}
                className="card-menu-link"
                role="menuitem"
                href={link.to}
                data-label-key={link.labelKey}
                onClick={handleInternalClick(link.to)}
              >
                {link.icon ? <FontAwesomeIcon icon={link.icon} aria-hidden="true" /> : null}
                <Translate contentKey={link.labelKey}>{link.labelKey}</Translate>
              </Dropdown.Item>
            ))}
            {externalLinks.map((link, index) => (
              <Dropdown.Item
                key={`${link.url}-${index}`}
                className="card-menu-link"
                role="menuitem"
                href={link.url}
                target="_blank"
                rel="noopener noreferrer"
              >
                {link.label}
              </Dropdown.Item>
            ))}
          </>
        )}
      </Dropdown.Menu>
    </Dropdown>
  );
}

export default CardMenu;
