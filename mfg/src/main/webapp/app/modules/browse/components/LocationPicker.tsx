import React from 'react';
import { Button, ButtonGroup } from 'react-bootstrap';
import { translate } from 'react-jhipster';

import type { CityKey } from '../api/types';

export interface LocationPickerProps {
  city: CityKey;
  onSelectCity: (city: CityKey) => void;
  onUseMyLocation: () => void;
}

export const LocationPicker = ({ city, onSelectCity, onUseMyLocation }: LocationPickerProps) => (
  <div
    className="browse-location-picker d-flex flex-wrap align-items-center gap-2"
    role="group"
    aria-label={translate('mfgBrowse.location.setLocation') as string}
    data-cy="location-picker"
  >
    <ButtonGroup size="sm" aria-label={translate('mfgBrowse.location.setLocation') as string}>
      <Button
        type="button"
        variant={city === 'RIYADH' ? 'primary' : 'outline-secondary'}
        aria-pressed={city === 'RIYADH'}
        onClick={() => onSelectCity('RIYADH')}
        data-cy="city-riyadh"
      >
        {translate('mfgBrowse.city.riyadh')}
      </Button>
      <Button
        type="button"
        variant={city === 'KHOBAR' ? 'primary' : 'outline-secondary'}
        aria-pressed={city === 'KHOBAR'}
        onClick={() => onSelectCity('KHOBAR')}
        data-cy="city-khobar"
      >
        {translate('mfgBrowse.city.khobar')}
      </Button>
    </ButtonGroup>
    <Button type="button" size="sm" variant="outline-secondary" onClick={onUseMyLocation} data-cy="use-my-location">
      {translate('mfgBrowse.location.useMyLocation')}
    </Button>
  </div>
);

export default LocationPicker;
