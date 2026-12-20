import React from 'react';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import {
  faArrowUpRightFromSquare,
  faBuilding,
  faCalendarDays,
  faChartLine,
  faChevronRight,
  faClock,
  faCreditCard,
  faFileImport,
  faIdCard,
  faLayerGroup,
  faList,
  faLocationDot,
  faPiggyBank,
  faShieldHalved,
  faStar,
  faTag,
  faWallet,
  faWaveSquare,
  type IconDefinition,
} from '@fortawesome/free-solid-svg-icons';
import { translate } from 'react-jhipster';
import { Link } from 'react-router';

import { registerTranslations } from 'app/shared/reducers/locale';

import { buildAdminGroups, entityDescriptionKey } from '../admin-catalog';

import '../home.scss';

// Register the microfrontend translations before the admin landing is rendered by the host application.
await registerTranslations();

const ENTITY_ICONS: Record<string, IconDefinition> = {
  'card-product': faCreditCard,
  merchant: faBuilding,
  branch: faLocationDot,
  'sale-season': faCalendarDays,
  'membership-programme': faStar,
  offer: faTag,
  'offer-window': faClock,
  'eligibility-rule': faShieldHalved,
  'user-card': faIdCard,
  'budget-envelope': faWallet,
  commitment: faList,
  'commitment-item': faList,
  'savings-event': faPiggyBank,
  'preference-signal': faWaveSquare,
  'usage-event': faChartLine,
};

export const AdminHome = () => {
  const groups = buildAdminGroups();

  return (
    <div className="mfg-home mfg-admin-home" data-testid="admin-home">
      <header className="mfg-home__hero">
        <div className="mfg-home__hero-copy">
          <span className="mfg-home__badge">
            <span className="mfg-home__badge-dot" aria-hidden="true" />
            {translate('home.admin.badge')}
          </span>
          <h1 className="mfg-home__title">{translate('home.admin.title')}</h1>
          <p className="mfg-home__subtitle">{translate('home.admin.subtitle')}</p>
        </div>
        <Link to="browse" className="mfg-home__ghost-btn" data-cy="admin-view-browse">
          {translate('home.admin.viewPublicBrowse')}
          <FontAwesomeIcon icon={faArrowUpRightFromSquare} aria-hidden="true" />
        </Link>
      </header>

      {groups.map(group => (
        <section key={group.id} className="mfg-home__group" data-testid={`admin-group-${group.id}`}>
          <div className="mfg-home__group-head">
            <h2>{translate(group.titleKey)}</h2>
            <span className="mfg-home__count">{group.links.length}</span>
            <span className="mfg-home__rule" aria-hidden="true" />
          </div>
          <div className="mfg-home__entity-grid">
            {group.links.map(link => (
              <Link key={link.id} to={link.to} className="mfg-home-tile" data-cy={`admin-entity-${link.id}`}>
                <span className="mfg-home-tile__icon" aria-hidden="true">
                  <FontAwesomeIcon icon={ENTITY_ICONS[link.id] ?? faLayerGroup} aria-hidden="true" />
                </span>
                <span className="mfg-home-tile__body">
                  <h3 className="mfg-home-tile__title">{translate(link.labelKey)}</h3>
                  <p className="mfg-home-tile__desc">{translate(entityDescriptionKey(link.id))}</p>
                </span>
                <FontAwesomeIcon className="mfg-home-tile__arrow" icon={faChevronRight} aria-hidden="true" />
              </Link>
            ))}
          </div>
        </section>
      ))}

      <div className="mfg-home__info-row">
        <article className="mfg-home__info-card">
          <span className="mfg-home__info-icon" aria-hidden="true">
            <FontAwesomeIcon icon={faFileImport} aria-hidden="true" />
          </span>
          <div className="mfg-home__info-body">
            <h3>{translate('home.admin.import.title')}</h3>
            <code className="mfg-home__code-pill">POST /api/admin/offers/import</code>
            <p>{translate('home.admin.import.body')}</p>
          </div>
        </article>
        <article className="mfg-home__info-card">
          <span className="mfg-home__info-icon" aria-hidden="true">
            <FontAwesomeIcon icon={faLayerGroup} aria-hidden="true" />
          </span>
          <div className="mfg-home__info-body">
            <h3>{translate('home.admin.tiers.title')}</h3>
            <div className="mfg-home__tier-rows">
              <div className="mfg-home__tier-row">
                <span className="mfg-home__tier-pill mfg-home__tier-pill--core">CORE</span>
                <span>{translate('home.admin.tiers.core')}</span>
              </div>
              <div className="mfg-home__tier-row">
                <span className="mfg-home__tier-pill mfg-home__tier-pill--background">BACKGROUND</span>
                <span>{translate('home.admin.tiers.background')}</span>
              </div>
            </div>
          </div>
        </article>
      </div>
    </div>
  );
};

export default AdminHome;
