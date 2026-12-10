import React from 'react';
import { translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { ALL_CLASSIFICATIONS } from './landing-settings';

export interface LandingBarProps {
  classifications: string[];
  active: string;
  onSelect: (classification: string) => void;
  isAdmin: boolean;
  onAddApp: () => void;
  onOpenSettings: () => void;
  /** Opens customize mode for the widget rail. */
  onCustomizeWidgets?: () => void;
  /** Labels the customize action differently once every widget is hidden. */
  widgetsHidden?: boolean;
  query?: string;
  onQuery?: (value: string) => void;
}

const classificationLabel = (classification: string) =>
  classification === ALL_CLASSIFICATIONS ? translate('landing.bar.allClassifications') : classification;

export function LandingBar({
  classifications,
  active,
  onSelect,
  isAdmin,
  onAddApp,
  onOpenSettings,
  onCustomizeWidgets,
  widgetsHidden = false,
  query,
  onQuery,
}: LandingBarProps) {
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

      <div className="landing-bar-actions">
        {onCustomizeWidgets ? (
          <button
            type="button"
            className="btn btn-outline-secondary landing-bar-widgets"
            onClick={onCustomizeWidgets}
            data-cy="landingCustomizeWidgets"
          >
            <FontAwesomeIcon icon="table-cells" aria-hidden="true" />
            <span>{translate(widgetsHidden ? 'landing.widget.show' : 'landing.widget.customize')}</span>
          </button>
        ) : null}

        <button
          type="button"
          className="btn btn-outline-secondary landing-bar-settings"
          onClick={onOpenSettings}
          aria-haspopup="dialog"
          data-cy="landingSettings"
        >
          <span>{translate('landing.bar.settings')}</span>
        </button>

        {isAdmin ? (
          <button
            type="button"
            className="btn btn-primary landing-bar-add"
            onClick={onAddApp}
            aria-haspopup="dialog"
            data-cy="landingAddService"
          >
            <FontAwesomeIcon icon="plus" aria-hidden="true" />
            <span>{translate('landing.bar.addService')}</span>
          </button>
        ) : null}
      </div>
    </div>
  );
}

export default LandingBar;
