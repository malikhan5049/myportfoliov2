import React from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';

export interface LocationFallbackNoticeProps {
  onRetry: () => void;
}

export const LocationFallbackNotice = ({ onRetry }: LocationFallbackNoticeProps) => (
  <div className="location-fallback-notice d-flex flex-wrap align-items-center gap-2" data-testid="location-fallback-notice">
    <span className="text-body-secondary">{translate('mfgBrowse.location.fallback')}</span>
    <Button type="button" size="sm" variant="outline-primary" onClick={onRetry} data-cy="location-fallback-retry">
      {translate('mfgBrowse.location.useMyLocation')}
    </Button>
  </div>
);

export default LocationFallbackNotice;
