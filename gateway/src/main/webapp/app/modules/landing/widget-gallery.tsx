import React, { useEffect, useState } from 'react';
import { translate } from 'react-jhipster';
import { Modal } from 'react-bootstrap';

import { WIDGET_SIZES, type WidgetKind, type WidgetSize } from './widget-rail';

export interface WidgetGalleryProps {
  open: boolean;
  defaultKind?: WidgetKind;
  defaultSize?: WidgetSize;
  onClose: () => void;
  /** `keepOpen` keeps the modal open for "Add another", which is a separate button in the footer. */
  onAdd: (kind: WidgetKind, size: WidgetSize, keepOpen: boolean) => void;
}

/** Everything this build can seat, grouped the way the design's gallery screenshot groups it. */
const CATEGORIES: { key: string; kinds: WidgetKind[] }[] = [
  { key: 'you', kinds: ['recentlyAdded', 'bookmarks'] },
  { key: 'tools', kinds: ['quickLinks'] },
  { key: 'gateway', kinds: ['gettingStarted'] },
];

const sizeLabel = (size: WidgetSize) => translate(`landing.widget.size${size.charAt(0).toUpperCase()}${size.slice(1)}`);

export function WidgetGallery({ open, defaultKind = 'recentlyAdded', defaultSize = 'small', onClose, onAdd }: WidgetGalleryProps) {
  const [kind, setKind] = useState<WidgetKind>(defaultKind);
  const [size, setSize] = useState<WidgetSize>(defaultSize);

  // Reopening the gallery always starts from the caller's defaults rather than the previous pick.
  useEffect(() => {
    if (open) {
      setKind(defaultKind);
      setSize(defaultSize);
    }
  }, [open, defaultKind, defaultSize]);

  return (
    <Modal show={open} onHide={onClose} centered animation={false} aria-labelledby="landing-widget-gallery-title">
      <Modal.Header closeButton closeLabel={translate('landing.widget.gallery.close')}>
        <Modal.Title id="landing-widget-gallery-title">{translate('landing.widget.gallery.title')}</Modal.Title>
      </Modal.Header>
      <Modal.Body>
        {CATEGORIES.map(category => (
          <section className="landing-widget-gallery-category" key={category.key}>
            <h4 className="landing-widget-gallery-heading">{translate(`landing.widget.gallery.${category.key}`)}</h4>
            <div className="landing-widget-gallery-tiles">
              {category.kinds.map(tile => (
                <button
                  key={tile}
                  type="button"
                  className={`landing-widget-tile${tile === kind ? ' landing-widget-tile--active' : ''}`}
                  aria-pressed={tile === kind}
                  onClick={() => setKind(tile)}
                  data-cy={`widgetTile-${tile}`}
                >
                  <span className="landing-widget-tile-title">{translate(`landing.widget.kinds.${tile}`)}</span>
                  <span className="landing-widget-tile-description">{translate(`landing.widget.descriptions.${tile}`)}</span>
                </button>
              ))}
            </div>
          </section>
        ))}

        <fieldset className="landing-widget-gallery-sizes">
          <legend className="landing-widget-gallery-heading">{translate('landing.widget.size')}</legend>
          {WIDGET_SIZES.map(option => (
            <label className="landing-widget-size-option" key={option}>
              <input
                type="radio"
                name="landing-widget-size"
                value={option}
                checked={option === size}
                onChange={() => setSize(option)}
                data-cy={`widgetSize-${option}`}
              />
              <span>{sizeLabel(option)}</span>
            </label>
          ))}
        </fieldset>

        <p className="landing-widget-gallery-hint">{translate('landing.widget.gallery.subtitle')}</p>
      </Modal.Body>
      <Modal.Footer>
        <button
          type="button"
          className="btn btn-outline-secondary"
          onClick={() => onAdd(kind, size, true)}
          data-cy="widgetGalleryAddAnother"
        >
          {translate('landing.widget.gallery.addAnother')}
        </button>
        <button type="button" className="btn btn-primary" onClick={() => onAdd(kind, size, false)} data-cy="widgetGalleryAdd">
          {translate('landing.widget.gallery.addWidget')}
        </button>
      </Modal.Footer>
    </Modal>
  );
}

export default WidgetGallery;
