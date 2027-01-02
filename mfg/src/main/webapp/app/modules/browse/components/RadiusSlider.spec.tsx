import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import RadiusSlider from './RadiusSlider';

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('RadiusSlider', () => {
  it('renders a styled 1-50 km control with default 10 km label, value pill, scale and gradient progress', () => {
    render(<RadiusSlider valueKm={10} onChange={vi.fn()} />);

    const slider = screen.getByRole('slider', { name: translate('mfgBrowse.radius.ariaLabel') as string }) as HTMLInputElement;
    expect(slider.getAttribute('type')).toBe('range');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('10');

    const label = screen.getByText('Within 10 km');
    expect(label.getAttribute('for')).toBe(slider.id);
    expect(slider.getAttribute('aria-valuetext')).toBe('Within 10 km');
    expect(screen.getByLabelText(translate('mfgBrowse.radius.ariaLabel') as string)).toBe(slider);

    const control = document.querySelector('[data-cy="radius-slider-control"]') as HTMLElement;
    expect(control.classList.contains('mfg-radius-slider')).toBe(true);
    expect(control.querySelector('.mfg-radius-slider__head')).toBeTruthy();
    expect(control.querySelector('.mfg-radius-slider__label')?.textContent).toBe('Within 10 km');
    expect(control.querySelector('[data-cy="radius-value"]')?.textContent).toBe('10 km');
    expect(control.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('1 km');
    expect(control.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('50 km');
    expect(slider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe(`${((10 - 1) / (50 - 1)) * 100}%`);
  });

  it('shows the clamped value, pill and full gradient progress for out-of-range values', () => {
    render(<RadiusSlider valueKm={60} onChange={vi.fn()} />);

    const slider = screen.getByRole('slider') as HTMLInputElement;
    expect(slider.value).toBe('50');
    expect(slider.getAttribute('aria-valuetext')).toBe('Within 50 km');
    expect(document.querySelector('[data-cy="radius-value"]')?.textContent).toBe('50 km');
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe('100%');
  });

  it('clamps values to 1-50 and emits kilometres on change', () => {
    const onChange = vi.fn();
    render(<RadiusSlider valueKm={10} onChange={onChange} />);
    const slider = screen.getByRole('slider', { name: translate('mfgBrowse.radius.ariaLabel') as string });

    fireEvent.change(slider, { target: { value: '50' } });
    expect(onChange).toHaveBeenLastCalledWith(50);

    fireEvent.change(slider, { target: { value: '60' } });
    expect(onChange).toHaveBeenLastCalledWith(50);

    fireEvent.change(slider, { target: { value: '0' } });
    expect(onChange).toHaveBeenLastCalledWith(1);
  });

  it('applies custom bounds, id and className while keeping the step at 1 km', () => {
    render(<RadiusSlider valueKm={15} onChange={vi.fn()} minKm={5} maxKm={30} id="custom-radius" className="extra" />);

    const slider = document.getElementById('custom-radius') as HTMLInputElement;
    expect(slider).toBeTruthy();
    expect(slider.min).toBe('5');
    expect(slider.max).toBe('30');
    expect(slider.step).toBe('1');
    expect(slider.closest('.mfg-radius-slider')?.classList.contains('extra')).toBe(true);
    expect(slider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(slider.closest('.mfg-radius-slider')?.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('5 km');
    expect(slider.closest('.mfg-radius-slider')?.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('30 km');
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe(`${((15 - 5) / (30 - 5)) * 100}%`);
  });
});
