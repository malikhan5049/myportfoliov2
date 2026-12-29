import React, { useId } from 'react';
import { translate } from 'react-jhipster';

import { clampRadiusKm, MAX_RADIUS_KM, MIN_RADIUS_KM, RADIUS_STEP_KM } from '../location';

export interface RadiusSliderProps {
  valueKm: number;
  onChange: (km: number) => void;
  minKm?: number;
  maxKm?: number;
  id?: string;
  className?: string;
}

export const RadiusSlider = ({ valueKm, onChange, minKm = MIN_RADIUS_KM, maxKm = MAX_RADIUS_KM, id, className }: RadiusSliderProps) => {
  const generatedId = useId();
  const sliderId = id ?? `mfg-radius-slider-${generatedId}`;
  const label = translate('mfgBrowse.radius.label', { km: valueKm }) as string;

  const handleChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    onChange(clampRadiusKm(Number(event.target.value)));
  };

  return (
    <div className={className ? `mfg-radius-slider ${className}` : 'mfg-radius-slider'} data-cy="radius-slider-control">
      <label className="form-label" htmlFor={sliderId}>
        {label}
      </label>
      <input
        id={sliderId}
        type="range"
        className="form-range"
        min={minKm}
        max={maxKm}
        step={RADIUS_STEP_KM}
        value={clampRadiusKm(valueKm)}
        aria-label={translate('mfgBrowse.radius.ariaLabel') as string}
        aria-valuetext={label}
        data-cy="radius-slider"
        onChange={handleChange}
      />
    </div>
  );
};

export default RadiusSlider;
