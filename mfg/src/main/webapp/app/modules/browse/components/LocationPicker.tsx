import React, { useMemo, useState } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';

import type { CityKey } from '../api/types';
import { CITY_REGISTRY } from '../cities';

export interface LocationPickerProps {
  city: CityKey;
  onSelectCity: (city: CityKey) => void;
  onUseMyLocation: () => void;
}

export const LocationPicker = ({ city, onSelectCity, onUseMyLocation }: LocationPickerProps) => {
  const [query, setQuery] = useState('');

  const matches = useMemo(() => {
    const trimmed = query.trim();
    if (!trimmed) {
      return CITY_REGISTRY;
    }
    const normalized = trimmed.toLowerCase();
    return CITY_REGISTRY.filter(
      entry =>
        entry.nameEn.toLowerCase().includes(normalized) || entry.key.toLowerCase().includes(normalized) || entry.nameAr.includes(trimmed),
    );
  }, [query]);

  return (
    <div
      className="browse-location-picker d-flex flex-wrap align-items-start gap-2"
      role="group"
      aria-label={translate('mfgBrowse.location.setLocation') as string}
      data-cy="location-picker"
    >
      <div className="browse-location-picker__cities">
        <input
          id="mfg-city-search"
          type="search"
          className="form-control form-control-sm"
          value={query}
          onChange={event => setQuery(event.target.value)}
          aria-label={translate('mfgBrowse.location.searchCitiesLabel') as string}
          placeholder={translate('mfgBrowse.location.searchCitiesPlaceholder') as string}
          data-cy="city-search"
        />
        <div className="browse-location-picker__list d-flex flex-wrap gap-1 mt-2" style={{ maxHeight: '12rem', overflowY: 'auto' }}>
          {matches.length > 0 ? (
            matches.map(entry => (
              <Button
                key={entry.key}
                type="button"
                size="sm"
                variant={city === entry.key ? 'primary' : 'outline-secondary'}
                aria-pressed={city === entry.key}
                onClick={() => onSelectCity(entry.key)}
                data-cy={`city-option-${entry.key.toLowerCase()}`}
              >
                {translate(entry.labelKey)}
              </Button>
            ))
          ) : (
            <span className="text-body-secondary small" data-cy="city-no-match">
              {translate('mfgBrowse.location.noCitiesMatch')}
            </span>
          )}
        </div>
      </div>
      <Button type="button" size="sm" variant="outline-secondary" onClick={onUseMyLocation} data-cy="use-my-location">
        {translate('mfgBrowse.location.useMyLocation')}
      </Button>
    </div>
  );
};

export default LocationPicker;
