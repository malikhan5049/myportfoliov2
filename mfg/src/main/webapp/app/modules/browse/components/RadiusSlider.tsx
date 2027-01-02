import React, { useId } from 'react';
import { translate } from 'react-jhipster';

import { clampRadiusKm, MAX_RADIUS_KM, MIN_RADIUS_KM, RADIUS_STEP_KM } from '../location';
import './radius-slider.scss';

export interface RadiusSliderProps {
  valueKm: number;
  onChange: (km: number) => void;
  onCommit?: () => void;
  minKm?: number;
  maxKm?: number;
  id?: string;
  className?: string;
}

export const RadiusSlider = ({
  valueKm,
  onChange,
  onCommit,
  minKm = MIN_RADIUS_KM,
  maxKm = MAX_RADIUS_KM,
  id,
  className,
}: RadiusSliderProps) => {
  const generatedId = useId();
  const sliderId = id ?? `mfg-radius-slider-${generatedId}`;
  const clampedValue = clampRadiusKm(valueKm);
  const label = translate('mfgBrowse.radius.label', { km: clampedValue }) as string;
  const valueLabel = translate('mfgBrowse.radius.value', { km: clampedValue }) as string;
  const range = maxKm - minKm;
  const progress = range > 0 ? ((clampedValue - minKm) / range) * 100 : 0;

  const handleChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    onChange(clampRadiusKm(Number(event.target.value)));
  };

  const handleCommit = () => {
    onCommit?.();
  };

  return (
    <div className={className ? `mfg-radius-slider ${className}` : 'mfg-radius-slider'} data-cy="radius-slider-control">
      <div className="mfg-radius-slider__head">
        <label className="mfg-radius-slider__label" htmlFor={sliderId}>
          {label}
        </label>
        <span className="mfg-radius-slider__value" data-cy="radius-value">
          {valueLabel}
        </span>
      </div>
      <input
        id={sliderId}
        type="range"
        className="form-range mfg-radius-slider__input"
        min={minKm}
        max={maxKm}
        step={RADIUS_STEP_KM}
        value={clampedValue}
        style={{ '--mfg-radius-progress': `${progress}%` } as React.CSSProperties}
        aria-label={translate('mfgBrowse.radius.ariaLabel') as string}
        aria-valuetext={label}
        data-cy="radius-slider"
        onChange={handleChange}
        onPointerUp={handleCommit}
        onTouchEnd={handleCommit}
        onKeyUp={handleCommit}
        onBlur={handleCommit}
      />
      <div className="mfg-radius-slider__scale">
        <span>{translate('mfgBrowse.radius.value', { km: minKm })}</span>
        <span>{translate('mfgBrowse.radius.value', { km: maxKm })}</span>
      </div>
    </div>
  );
};

export default RadiusSlider;
