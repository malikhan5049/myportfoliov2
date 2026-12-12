import React, { useMemo, useState } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

import { ALL_CLASSIFICATIONS, DEFAULT_LANDING_SETTINGS, type LandingSettings } from './landing-settings';
import { LandingBar } from './landing-bar';
import { LANDING_SETTINGS_STORAGE_KEY, persistLandingSettings, readStoredLandingSettings, SettingsDrawer } from './settings-drawer';

const translations = {
  'landing.bar.search': 'Search',
  'landing.bar.searchPlaceholder': 'Search by name, tag or developer',
  'landing.bar.classification': 'Classification',
  'landing.bar.allClassifications': 'All classifications',
  'landing.bar.settings': 'Display settings',
  'landing.bar.addService': 'Add service',
  'landing.settings.title': 'Display settings',
  'landing.settings.defaultClassification': 'Default classification',
  'landing.settings.density': 'Density',
  'landing.settings.densityComfortable': 'Comfortable',
  'landing.settings.densityCompact': 'Compact',
  'landing.settings.hiddenClassifications': 'Hidden classifications',
  'landing.settings.hiddenEmpty': 'No classifications loaded yet',
  'landing.settings.showEngagement': 'Show engagement',
  'landing.settings.reset': 'Reset to defaults',
  'landing.settings.save': 'Save',
  'landing.settings.cancel': 'Cancel',
  'landing.settings.close': 'Close',
};

const CLASSIFICATIONS = ['Productivity', 'External'];

const readStored = (): LandingSettings | null => {
  const raw = window.localStorage.getItem(LANDING_SETTINGS_STORAGE_KEY);
  return raw ? (JSON.parse(raw) as LandingSettings) : null;
};

const drawer = (): HTMLElement => {
  const node = document.querySelector('[data-cy="landingSettingsDrawer"]');
  if (!node) {
    throw new Error('settings drawer is not rendered');
  }
  return node as HTMLElement;
};

/**
 * Mirrors how `Landing` wires the drawer to `LandingBar`: the bar receives the visible (unhidden)
 * classifications, the drawer receives the same full list production passes, saving applies the
 * settings and closes the drawer, cancelling only closes it.
 */
const Harness = ({
  open = true,
  settings,
  onSave,
  onCancel,
}: {
  open?: boolean;
  settings?: LandingSettings;
  onSave?: (next: LandingSettings) => void;
  onCancel?: () => void;
}) => {
  const [isOpen, setIsOpen] = useState(open);
  const [saved, setSaved] = useState<LandingSettings>(() => settings ?? readStoredLandingSettings() ?? DEFAULT_LANDING_SETTINGS);

  const classifications = useMemo(
    () => CLASSIFICATIONS.filter(classification => !saved.hiddenClassifications.includes(classification)),
    [saved.hiddenClassifications],
  );

  const handleSave = (next: LandingSettings) => {
    setSaved(next);
    setIsOpen(false);
    onSave?.(next);
  };

  const handleCancel = () => {
    setIsOpen(false);
    onCancel?.();
  };

  return (
    <>
      <LandingBar
        classifications={classifications}
        active={ALL_CLASSIFICATIONS}
        onSelect={() => undefined}
        isAdmin={false}
        onAddApp={() => undefined}
        onOpenSettings={() => setIsOpen(true)}
      />
      <button type="button" data-testid="reopen" onClick={() => setIsOpen(true)}>
        reopen
      </button>
      <SettingsDrawer open={isOpen} settings={saved} classifications={CLASSIFICATIONS} onCancel={handleCancel} onSave={handleSave} />
    </>
  );
};

describe('SettingsDrawer', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
    window.localStorage.clear();
  });

  it('keeps draft edits out of localStorage until Save', () => {
    render(<Harness />);
    const panel = within(drawer());

    fireEvent.click(panel.getByLabelText('Compact'));
    fireEvent.click(panel.getByLabelText('External'));
    fireEvent.click(panel.getByLabelText('Show engagement'));

    expect(readStored()).toBeNull();
    expect((panel.getByLabelText('Compact') as HTMLInputElement).checked).toBe(true);
  });

  it('persists the draft under portfolio-landing-settings on Save and reports it', () => {
    const onSave = vi.fn();
    render(<Harness onSave={onSave} />);
    const panel = within(drawer());

    fireEvent.click(panel.getByLabelText('Compact'));
    fireEvent.click(panel.getByLabelText('External'));
    fireEvent.click(panel.getByRole('button', { name: 'Save' }));

    expect(onSave).toHaveBeenCalledTimes(1);
    expect(onSave.mock.calls[0][0]).toEqual({
      ...DEFAULT_LANDING_SETTINGS,
      density: 'compact',
      hiddenClassifications: ['External'],
    });
    expect(readStored()).toEqual({
      ...DEFAULT_LANDING_SETTINGS,
      density: 'compact',
      hiddenClassifications: ['External'],
    });
  });

  it('restores the previous values on Cancel without persisting the draft', () => {
    const onCancel = vi.fn();
    render(<Harness onCancel={onCancel} settings={{ ...DEFAULT_LANDING_SETTINGS, density: 'comfortable' }} />);

    fireEvent.click(within(drawer()).getByLabelText('Compact'));
    fireEvent.click(within(drawer()).getByRole('button', { name: 'Cancel' }));

    expect(onCancel).toHaveBeenCalledTimes(1);
    expect(readStored()).toBeNull();

    fireEvent.click(screen.getByTestId('reopen'));
    const panel = within(drawer());
    expect((panel.getByLabelText('Comfortable') as HTMLInputElement).checked).toBe(true);
    expect((panel.getByLabelText('Compact') as HTMLInputElement).checked).toBe(false);
    expect((panel.getByLabelText('External') as HTMLInputElement).checked).toBe(false);
  });

  it('opens the persisted settings when the drawer reopens', () => {
    persistLandingSettings({ ...DEFAULT_LANDING_SETTINGS, density: 'compact', defaultClassification: 'Productivity' });
    render(<Harness />);

    const panel = within(drawer());
    expect((panel.getByLabelText('Compact') as HTMLInputElement).checked).toBe(true);
    expect((panel.getByLabelText('Default classification') as HTMLSelectElement).value).toBe('Productivity');
  });

  it('renders every label from the registered i18n bundle', () => {
    render(<Harness />);
    const panel = within(drawer());

    expect(panel.getByRole('heading', { name: 'Display settings' })).toBeTruthy();
    expect(panel.getByRole('heading', { name: 'Default classification' })).toBeTruthy();
    expect(panel.getByRole('heading', { name: 'Density' })).toBeTruthy();
    expect(panel.getByText('Comfortable')).toBeTruthy();
    expect(panel.getByText('Compact')).toBeTruthy();
    expect(panel.getByRole('heading', { name: 'Hidden classifications' })).toBeTruthy();
    expect(panel.getByText('Show engagement')).toBeTruthy();
    expect(panel.getByRole('button', { name: 'Reset to defaults' })).toBeTruthy();
    expect(panel.getByRole('button', { name: 'Save' })).toBeTruthy();
    expect(panel.getByRole('button', { name: 'Cancel' })).toBeTruthy();
    expect(panel.getByRole('button', { name: 'Close' })).toBeTruthy();
    expect(panel.getByRole('option', { name: 'All classifications' })).toBeTruthy();
  });

  it('excludes a hidden classification from the LandingBar once saved', () => {
    render(<Harness />);

    expect(screen.getByRole('button', { name: 'External' })).toBeTruthy();

    fireEvent.click(within(drawer()).getByLabelText('External'));
    fireEvent.click(within(drawer()).getByRole('button', { name: 'Save' }));

    expect(screen.queryByRole('button', { name: 'External' })).toBeNull();
    expect(screen.getByRole('button', { name: 'Productivity' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'All classifications' }).getAttribute('aria-pressed')).toBe('true');
  });

  it('lists an already-hidden classification as checked when reopened', () => {
    render(<Harness />);

    fireEvent.click(within(drawer()).getByLabelText('External'));
    fireEvent.click(within(drawer()).getByRole('button', { name: 'Save' }));

    fireEvent.click(screen.getByTestId('reopen'));
    const checkbox = within(drawer()).getByLabelText('External') as HTMLInputElement;
    expect(checkbox.checked).toBe(true);
  });

  it('treats the all sentinel as no default filter', () => {
    render(<Harness />);
    const panel = within(drawer());

    expect((panel.getByLabelText('Default classification') as HTMLSelectElement).value).toBe(ALL_CLASSIFICATIONS);
    expect((panel.getByLabelText('Default classification') as HTMLSelectElement).selectedOptions[0].textContent).toBe(
      'All classifications',
    );
  });
});
