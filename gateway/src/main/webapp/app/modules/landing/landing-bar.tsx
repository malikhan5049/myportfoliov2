import React from 'react';
import { translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import { Link } from 'react-router';

import { ALL_CLASSIFICATIONS } from './landing-settings';

export interface LandingBarProps {
  classifications: string[];
  active: string;
  onSelect: (classification: string) => void;
  isAdmin: boolean;
  query?: string;
  onQuery?: (value: string) => void;
}

const classificationLabel = (classification: string) =>
  classification === ALL_CLASSIFICATIONS ? translate('landing.bar.allClassifications') : classification;

export function LandingBar({ classifications, active, onSelect, isAdmin, query, onQuery }: LandingBarProps) {
  return (
    <div className="landing-bar" data-cy="landingBar">
      <div className="landing-bar-search">
        <label className="landing-bar-search-label" htmlFor="landing-search">
          {translate('landing.bar.search')}
        </label>
        <input
          id="landing-search"
          type="search"
          className="form-control"
          placeholder={translate('landing.bar.searchPlaceholder')}
          value={query ?? ''}
          onChange={event => onQuery?.(event.target.value)}
          data-cy="landingSearch"
        />
      </div>

      <div className="landing-bar-classifications" role="group" aria-label={translate('landing.bar.classification')}>
        {[ALL_CLASSIFICATIONS, ...classifications].map(classification => (
          <button
            key={classification}
            type="button"
            className={`landing-chip${classification === active ? ' landing-chip--active' : ''}`}
            aria-pressed={classification === active}
            onClick={() => onSelect(classification)}
            data-cy={`landingClassification-${classification}`}
          >
            {classificationLabel(classification)}
          </button>
        ))}
      </div>

      {isAdmin ? (
        <Link to="/app-card/new" className="btn btn-primary landing-bar-add" data-cy="landingAddService">
          <FontAwesomeIcon icon="plus" aria-hidden="true" />
          <span>{translate('landing.bar.addService')}</span>
        </Link>
      ) : null}
    </div>
  );
}

export default LandingBar;
