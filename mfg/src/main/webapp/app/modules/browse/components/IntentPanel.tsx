import React, { useEffect, useState } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';

import type { IntentChip } from '../intent';

export interface IntentPanelProps {
  open: boolean;
  selectedChips: IntentChip[];
  queryText: string;
  onToggleChip: (chip: IntentChip) => void;
  onApplyText: (text: string) => void;
  onClear: () => void;
  onClose: () => void;
}

const CHIP_ORDER: IntentChip[] = ['EAT', 'FUN', 'SHOP'];

const CHIP_LABEL_KEYS: Record<IntentChip, string> = {
  EAT: 'mfgBrowse.intent.eat',
  FUN: 'mfgBrowse.intent.fun',
  SHOP: 'mfgBrowse.intent.shop',
};

export const IntentPanel = ({ open, selectedChips, queryText, onToggleChip, onApplyText, onClear, onClose }: IntentPanelProps) => {
  const [text, setText] = useState(queryText);

  useEffect(() => {
    setText(queryText);
  }, [queryText]);

  if (!open) {
    return null;
  }

  const apply = () => {
    onApplyText(text);
  };

  const handleSubmit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    apply();
  };

  const clear = () => {
    setText('');
    onClear();
  };

  return (
    <div className="browse-intent-panel card mb-3" id="browse-intent-panel" data-cy="intent-panel">
      <div className="card-body">
        <div className="d-flex justify-content-between align-items-center mb-3">
          <span className="fw-semibold">{translate('mfgBrowse.whatDoYouWant')}</span>
          <Button type="button" size="sm" variant="outline-secondary" onClick={onClose}>
            {translate('mfgBrowse.intent.close')}
          </Button>
        </div>

        <div className="d-flex flex-wrap gap-2" role="group" aria-label={translate('mfgBrowse.whatDoYouWant') as string}>
          {CHIP_ORDER.map(chip => {
            const selected = selectedChips.includes(chip);
            return (
              <Button
                key={chip}
                type="button"
                size="sm"
                variant={selected ? 'primary' : 'outline-secondary'}
                aria-pressed={selected}
                onClick={() => onToggleChip(chip)}
                data-cy={`intent-chip-${chip.toLowerCase()}`}
              >
                {translate(CHIP_LABEL_KEYS[chip])}
              </Button>
            );
          })}
        </div>

        <form className="d-flex flex-wrap align-items-end gap-2 mt-3" onSubmit={handleSubmit}>
          <div className="flex-grow-1">
            <label className="form-label" htmlFor="browse-intent-text">
              {translate('mfgBrowse.intent.freeTextLabel')}
            </label>
            <input
              id="browse-intent-text"
              type="text"
              className="form-control"
              value={text}
              placeholder={translate('mfgBrowse.intent.placeholder') as string}
              onChange={event => setText(event.target.value)}
              data-cy="intent-text"
            />
          </div>
          <Button type="button" variant="primary" onClick={apply} data-cy="intent-text-apply">
            {translate('mfgBrowse.intent.apply')}
          </Button>
          <Button type="button" variant="outline-secondary" onClick={clear}>
            {translate('mfgBrowse.intent.clear')}
          </Button>
        </form>
      </div>
    </div>
  );
};

export default IntentPanel;
