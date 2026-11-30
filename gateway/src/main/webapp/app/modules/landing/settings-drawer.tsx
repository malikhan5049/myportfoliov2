import React, { useCallback, useEffect, useId, useRef, useState } from 'react';
import { translate } from 'react-jhipster';
import { Offcanvas } from 'react-bootstrap';

import { ALL_CLASSIFICATIONS, DEFAULT_LANDING_SETTINGS, type LandingDensity, type LandingSettings } from './landing-settings';

/** Where the drawer keeps its saved settings; the landing feed reads the same key. */
export const LANDING_SETTINGS_STORAGE_KEY = 'portfolio-landing-settings';

export interface SettingsDrawerProps {
  open: boolean;
  onCancel: () => void;
  onSave: (settings: LandingSettings) => void;
  /** Settings shown when the drawer opens; falls back to the persisted values. */
  settings?: LandingSettings;
  /** Classifications the current feed knows about, used for the filter controls. */
  classifications?: string[];
}

const isDensity = (value: unknown): value is LandingDensity => value === 'comfortable' || value === 'compact';

const trimAll = (values: unknown[]): string[] => {
  const seen = new Set<string>();
  for (const value of values) {
    if (typeof value === 'string') {
      const trimmed = value.trim();
      if (trimmed) {
        seen.add(trimmed);
      }
    }
  }
  return [...seen];
};

/** Defensive parse of anything read back from localStorage. */
const normalizeSettings = (value: unknown): LandingSettings | null => {
  if (!value || typeof value !== 'object') {
    return null;
  }
  const candidate = value as Partial<LandingSettings>;
  const defaultClassification =
    typeof candidate.defaultClassification === 'string' && candidate.defaultClassification.trim()
      ? candidate.defaultClassification.trim()
      : DEFAULT_LANDING_SETTINGS.defaultClassification;

  return {
    defaultClassification,
    density: isDensity(candidate.density) ? candidate.density : DEFAULT_LANDING_SETTINGS.density,
    hiddenClassifications: Array.isArray(candidate.hiddenClassifications)
      ? trimAll(candidate.hiddenClassifications)
      : [...DEFAULT_LANDING_SETTINGS.hiddenClassifications],
    showEngagement: typeof candidate.showEngagement === 'boolean' ? candidate.showEngagement : DEFAULT_LANDING_SETTINGS.showEngagement,
  };
};

/** Persisted settings, or `null` when nothing usable has been saved yet. */
export const readStoredLandingSettings = (): LandingSettings | null => {
  try {
    const raw = window.localStorage.getItem(LANDING_SETTINGS_STORAGE_KEY);
    return raw ? normalizeSettings(JSON.parse(raw)) : null;
  } catch {
    return null;
  }
};

/** Persisted settings with the defaults applied. */
export const readLandingSettings = (): LandingSettings => readStoredLandingSettings() ?? DEFAULT_LANDING_SETTINGS;

/** Writes the settings; only ever called from an explicit Save. */
export const persistLandingSettings = (settings: LandingSettings): void => {
  try {
    window.localStorage.setItem(LANDING_SETTINGS_STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // storage can be unavailable (private mode); the in-memory settings still apply
  }
};

export function SettingsDrawer({ open, onCancel, onSave, settings, classifications = [] }: SettingsDrawerProps) {
  const headingId = useId();
  const knownClassifications = trimAll(classifications);
  const [draft, setDraft] = useState<LandingSettings>(() => settings ?? readLandingSettings());
  const wasOpenRef = useRef(open);

  // Reset the draft from the applied settings on every open transition so a cancelled edit
  // is discarded, while editing itself never touches storage.
  useEffect(() => {
    if (open && !wasOpenRef.current) {
      setDraft(settings ?? readLandingSettings());
    }
    wasOpenRef.current = open;
  }, [open, settings]);

  const setDefaultClassification = useCallback((value: string) => {
    setDraft(current => ({ ...current, defaultClassification: value }));
  }, []);

  const setDensity = useCallback((value: LandingDensity) => {
    setDraft(current => ({ ...current, density: value }));
  }, []);

  const toggleHidden = useCallback((classification: string) => {
    setDraft(current => ({
      ...current,
      hiddenClassifications: current.hiddenClassifications.includes(classification)
        ? current.hiddenClassifications.filter(item => item !== classification)
        : [...current.hiddenClassifications, classification],
    }));
  }, []);

  const toggleEngagement = useCallback(() => {
    setDraft(current => ({ ...current, showEngagement: !current.showEngagement }));
  }, []);

  const handleSave = useCallback(() => {
    const next: LandingSettings = { ...draft, hiddenClassifications: [...draft.hiddenClassifications] };
    persistLandingSettings(next);
    onSave(next);
  }, [draft, onSave]);

  const handleReset = useCallback(() => {
    setDraft({ ...DEFAULT_LANDING_SETTINGS, hiddenClassifications: [...DEFAULT_LANDING_SETTINGS.hiddenClassifications] });
  }, []);

  const defaultOptions = [...new Set([ALL_CLASSIFICATIONS, ...knownClassifications, draft.defaultClassification])];

  if (!open) {
    return null;
  }

  return (
    <Offcanvas show={open} onHide={onCancel} placement="end" className="landing-settings-drawer" aria-labelledby={headingId}>
      <div className="landing-settings-panel d-flex flex-column h-100" data-cy="landingSettingsDrawer">
        <header className="landing-settings-header d-flex align-items-center justify-content-between gap-2 p-3 border-bottom">
          <h2 id={headingId} className="landing-settings-title h5 mb-0">
            {translate('landing.settings.title')}
          </h2>
          <button
            type="button"
            className="btn-close"
            aria-label={translate('landing.settings.close')}
            onClick={onCancel}
            data-cy="landingSettingsClose"
          />
        </header>

        <div className="landing-settings-body flex-grow-1 overflow-auto p-3">
          <section className="landing-settings-section mb-4">
            <h3 className="landing-settings-section-title h6 text-uppercase text-body-secondary">
              {translate('landing.settings.defaultClassification')}
            </h3>
            <label className="form-label visually-hidden" htmlFor={`${headingId}-default`}>
              {translate('landing.settings.defaultClassification')}
            </label>
            <select
              id={`${headingId}-default`}
              className="form-select"
              value={draft.defaultClassification}
              onChange={event => setDefaultClassification(event.target.value)}
              data-cy="landingSettingsDefaultClassification"
            >
              {defaultOptions.map(classification => (
                <option key={classification} value={classification}>
                  {classification === ALL_CLASSIFICATIONS ? translate('landing.bar.allClassifications') : classification}
                </option>
              ))}
            </select>
          </section>

          <section className="landing-settings-section mb-4">
            <h3 className="landing-settings-section-title h6 text-uppercase text-body-secondary">
              {translate('landing.settings.density')}
            </h3>
            <div className="landing-settings-field d-flex flex-wrap gap-3">
              {(
                [
                  ['comfortable', 'landing.settings.densityComfortable'],
                  ['compact', 'landing.settings.densityCompact'],
                ] as const
              ).map(([value, labelKey]) => (
                <div className="form-check" key={value}>
                  <input
                    id={`${headingId}-density-${value}`}
                    className="form-check-input"
                    type="radio"
                    name={`${headingId}-density`}
                    checked={draft.density === value}
                    onChange={() => setDensity(value)}
                    data-cy={`landingSettingsDensity-${value}`}
                  />
                  <label className="form-check-label" htmlFor={`${headingId}-density-${value}`}>
                    {translate(labelKey)}
                  </label>
                </div>
              ))}
            </div>
          </section>

          <section className="landing-settings-section mb-4">
            <h3 className="landing-settings-section-title h6 text-uppercase text-body-secondary">
              {translate('landing.settings.hiddenClassifications')}
            </h3>
            {knownClassifications.length === 0 ? (
              <p className="landing-settings-hint text-body-secondary mb-0">{translate('landing.settings.hiddenEmpty')}</p>
            ) : (
              <div className="landing-settings-field d-flex flex-column gap-2">
                {knownClassifications.map(classification => (
                  <div className="form-check" key={classification}>
                    <input
                      id={`${headingId}-hidden-${classification}`}
                      className="form-check-input"
                      type="checkbox"
                      checked={draft.hiddenClassifications.includes(classification)}
                      onChange={() => toggleHidden(classification)}
                      data-cy={`landingSettingsHidden-${classification}`}
                    />
                    <label className="form-check-label" htmlFor={`${headingId}-hidden-${classification}`}>
                      {classification}
                    </label>
                  </div>
                ))}
              </div>
            )}
          </section>

          <section className="landing-settings-section">
            <div className="form-check form-switch">
              <input
                id={`${headingId}-engagement`}
                className="form-check-input"
                type="checkbox"
                role="switch"
                checked={draft.showEngagement}
                onChange={toggleEngagement}
                data-cy="landingSettingsShowEngagement"
              />
              <label className="form-check-label" htmlFor={`${headingId}-engagement`}>
                {translate('landing.settings.showEngagement')}
              </label>
            </div>
            <button type="button" className="btn btn-link px-0 mt-2" onClick={handleReset} data-cy="landingSettingsReset">
              {translate('landing.settings.reset')}
            </button>
          </section>
        </div>

        <footer className="landing-settings-footer d-flex justify-content-end gap-2 p-3 border-top">
          <button type="button" className="btn btn-outline-secondary" onClick={onCancel} data-cy="landingSettingsCancel">
            {translate('landing.settings.cancel')}
          </button>
          <button type="button" className="btn btn-primary" onClick={handleSave} data-cy="landingSettingsSave">
            {translate('landing.settings.save')}
          </button>
        </footer>
      </div>
    </Offcanvas>
  );
}

export default SettingsDrawer;
