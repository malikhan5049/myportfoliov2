import React, { useRef, useState } from 'react';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import dayjs from 'dayjs';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { COVER_ACCEPT_ATTRIBUTE, cardCoverErrorKey, validateCoverFile, type CoverValidationError } from './cover-upload';
import type { ServiceAvailability } from './use-service-status';

import defaultAvatar from '/content/images/landing-default-avatar.svg';
import defaultCover from '/content/images/landing-default-cover.svg';

import './app-card.scss';

/** Resolved asset urls used when the entity has no avatar/cover of its own. */
export const DEFAULT_AVATAR_SRC = defaultAvatar;
export const DEFAULT_COVER_SRC = defaultCover;

export interface AppCardProps {
  card: IAppCard;
  bookmark?: React.ReactNode;
  menu?: React.ReactNode;
  footer?: React.ReactNode;
  canEdit?: boolean;
  onCoverChange?: (card: IAppCard, file: File) => void;
  /** Availability of an internal service card; external (or unread) cards pass `undefined`. */
  serviceStatus?: ServiceAvailability;
}

const parseTags = (tags?: string | null): string[] =>
  (tags ?? '')
    .split(',')
    .map(tag => tag.trim())
    .filter(Boolean);

const linkRel = (internal?: boolean) => (internal ? undefined : 'noopener noreferrer');

const ACCENT_KEYS = ['blog', 'store'] as const;

export function AppCard({ card, bookmark, menu, footer, canEdit, onCoverChange, serviceStatus }: AppCardProps) {
  const coverInputRef = useRef<HTMLInputElement>(null);
  const [coverError, setCoverError] = useState<CoverValidationError | null>(null);
  // A stopped service is not editable: the pencil would suggest cover changes that no longer apply.
  const coverEditable = canEdit === true && typeof onCoverChange === 'function' && serviceStatus !== 'NOT_RUNNING';

  const tags = parseTags(card.tags);
  const href = card.targetUrl || '#';
  const rel = linkRel(card.internal);
  const accentKey = ACCENT_KEYS.find(key => key === card.serviceKey?.toLowerCase());
  const statusClass = serviceStatus === 'DOWN' ? 'app-card--down' : serviceStatus === 'NOT_RUNNING' ? 'app-card--not-running' : '';
  const articleClass = [`app-card${accentKey ? ` app-card--${accentKey}` : ''}`, statusClass].filter(Boolean).join(' ');

  const metadata: React.ReactNode[] = [];
  if (card.addedDate) {
    metadata.push(
      <span className="app-card-meta-item" key="added">
        {translate('landing.card.addedOn', { date: dayjs(card.addedDate).format('LL') })}
      </span>,
    );
  }
  if (card.setupMinutes) {
    metadata.push(
      <span className="app-card-meta-item" key="setup">
        {translate('landing.card.setupTime', { minutes: card.setupMinutes })}
      </span>,
    );
  } else if (card.classification) {
    metadata.push(
      <span className="app-card-meta-item" key="classification">
        {card.classification}
      </span>,
    );
  }

  const handleCoverSelected = (event: React.ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    // Reset before validating so selecting the same file again still fires a change event.
    event.target.value = '';
    if (!file) {
      return;
    }
    const error = validateCoverFile(file);
    setCoverError(error);
    if (error === null) {
      onCoverChange?.(card, file);
    }
  };

  const linkProps = serviceStatus === 'NOT_RUNNING' ? { 'aria-disabled': 'true' as const } : { href, target: '_blank' as const, rel };

  return (
    <article className={articleClass} data-cy="appCard">
      {/* The overlay is `aria-hidden` + `tabIndex={-1}` so it stays out of the accessibility tree and the
          tab order — the visible title link is the real affordance — and `onMouseDown` stops a mouse
          click from focusing an element assistive tech can no longer see. */}
      <a
        className="app-card-hitbox"
        {...linkProps}
        tabIndex={-1}
        aria-hidden="true"
        onMouseDown={event => event.preventDefault()}
        data-cy="appCardHitbox"
      />
      <header className="app-card-header">
        <span className="app-card-avatar-wrap">
          <img className="app-card-avatar" src={card.developerAvatarUrl || DEFAULT_AVATAR_SRC} alt="" />
        </span>
        <span
          className={`app-card-source-badge app-card-source-badge--${card.internal ? 'internal' : 'external'}`}
          data-cy="appCard-sourceBadge"
        >
          <FontAwesomeIcon icon={card.internal ? 'lock' : 'cloud'} aria-hidden="true" />
          <Translate contentKey={card.internal ? 'landing.card.internal' : 'landing.card.external'}>Internal</Translate>
        </span>
        {(serviceStatus === 'DOWN' || serviceStatus === 'NOT_RUNNING') && (
          <span
            className={`app-card-status app-card-status--${serviceStatus === 'DOWN' ? 'down' : 'not-running'}`}
            data-cy="appCard-status"
          >
            <Translate contentKey={serviceStatus === 'DOWN' ? 'landing.card.status.down' : 'landing.card.status.notRunning'}>
              {serviceStatus === 'DOWN' ? 'Down' : 'Not running'}
            </Translate>
          </span>
        )}
        <div className="app-card-actions">
          <a className="app-card-open" {...linkProps} data-cy="appCard-open">
            <Translate contentKey="landing.card.open">Open service</Translate>
            <FontAwesomeIcon icon="link" aria-hidden="true" />
          </a>
          {bookmark ? <span className="app-card-bookmark">{bookmark}</span> : null}
          {menu ? <span className="app-card-menu">{menu}</span> : null}
        </div>
      </header>

      <div className="app-card-title-band">
        <h3 className="app-card-title">
          <a className="app-card-title-link" {...linkProps}>
            {card.title}
          </a>
        </h3>
      </div>

      <div className="app-card-tags-block">
        {tags.length > 0 ? (
          <ul className="app-card-tags" aria-label={translate('landing.card.tags')}>
            {tags.map(tag => (
              <li className="app-card-tag" key={tag}>
                #{tag}
              </li>
            ))}
            {/* Rendered after the real tags; the compact cap excludes `.app-card-tag--more` so this chip survives it. */}
            {tags.length > 2 ? (
              <li className="app-card-tag app-card-tag--more" data-cy="appCardTagOverflow">
                +{tags.length - 2}
              </li>
            ) : null}
          </ul>
        ) : (
          <p className="app-card-tags-empty">{translate('landing.card.noTags')}</p>
        )}
      </div>

      {metadata.length > 0 && (
        <p className="app-card-meta">
          {metadata.map((item, index) => (
            <React.Fragment key={index}>
              {index > 0 && (
                <span className="app-card-meta-separator" aria-hidden="true">
                  ·
                </span>
              )}
              {item}
            </React.Fragment>
          ))}
        </p>
      )}

      <div className="app-card-cover-wrap">
        {coverEditable ? (
          <button
            type="button"
            className="app-card-cover-edit"
            data-cy="appCardCoverEdit"
            aria-label={translate('landing.card.editCover')}
            title={translate('landing.card.editCover')}
            onClick={() => coverInputRef.current?.click()}
          >
            <FontAwesomeIcon icon="pencil-alt" aria-hidden="true" />
          </button>
        ) : null}
        <img className="app-card-cover" src={card.coverImageUrl || DEFAULT_COVER_SRC} alt="" />
        {coverEditable ? (
          <input
            ref={coverInputRef}
            className="app-card-cover-input"
            data-cy="appCardCoverInput"
            type="file"
            accept={COVER_ACCEPT_ATTRIBUTE}
            tabIndex={-1}
            hidden
            onChange={handleCoverSelected}
          />
        ) : null}
        {coverEditable && coverError ? (
          <p className="app-card-cover-error" role="alert">
            {translate(cardCoverErrorKey(coverError))}
          </p>
        ) : null}
      </div>

      {footer ? <footer className="app-card-footer">{footer}</footer> : null}
    </article>
  );
}

export default AppCard;
