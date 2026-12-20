import React from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';

import type { OfferView } from '../location';

export interface OfferViewToggleProps {
  view: OfferView;
  onChange: (view: OfferView) => void;
}

export const OfferViewToggle = ({ view, onChange }: OfferViewToggleProps) => (
  <div className="d-flex gap-1" role="group" aria-label={translate('mfgBrowse.view.label') as string} data-cy="offer-view-toggle">
    <Button
      type="button"
      size="sm"
      variant={view === 'cards' ? 'primary' : 'outline-secondary'}
      aria-pressed={view === 'cards'}
      data-cy="offer-view-cards"
      onClick={() => onChange('cards')}
    >
      {translate('mfgBrowse.view.cards')}
    </Button>
    <Button
      type="button"
      size="sm"
      variant={view === 'map' ? 'primary' : 'outline-secondary'}
      aria-pressed={view === 'map'}
      data-cy="offer-view-map"
      onClick={() => onChange('map')}
    >
      {translate('mfgBrowse.view.map')}
    </Button>
  </div>
);

export default OfferViewToggle;
