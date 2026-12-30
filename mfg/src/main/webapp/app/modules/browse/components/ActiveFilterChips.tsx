import React from 'react';
import { translate } from 'react-jhipster';

import type { AppliedFilters, TaxonomyDimension, TaxonomyTerm } from '../api/types';
import type { BrowseFilters } from '../browse-filters';
import { resolveTaxonomyLabel } from '../taxonomy';

export interface ActiveFilterChipsProps {
  filters: BrowseFilters;
  terms: TaxonomyTerm[];
  applied: AppliedFilters;
  locale: string;
  onRemove: (kind: keyof BrowseFilters, value?: string | number) => void;
  onClearAll: () => void;
  showClearAll?: boolean;
}

interface ChipDescriptor {
  key: string;
  kind: keyof BrowseFilters;
  value?: string | number;
  name: string;
}

const taxonomyLabelFor = (terms: TaxonomyTerm[], code: string, dimension: TaxonomyDimension, locale: string): string => {
  const term = terms.find(item => item.code === code && item.dimension === dimension) ?? terms.find(item => item.code === code);
  return resolveTaxonomyLabel(term ?? { code, dimension }, locale);
};

const labelledValue = (labelKey: string, value: string | number): string => `${translate(labelKey) as string}: ${value}`;

export const buildActiveChips = (filters: BrowseFilters, terms: TaxonomyTerm[], locale: string): ChipDescriptor[] => {
  const chips: ChipDescriptor[] = [];

  for (const code of filters.category) {
    chips.push({
      key: `category-${code}`,
      kind: 'category',
      value: code,
      name: taxonomyLabelFor(terms, code, 'DOMAIN', locale),
    });
  }

  for (const code of filters.offerTypes) {
    chips.push({
      key: `offerTypes-${code}`,
      kind: 'offerTypes',
      value: code,
      name: taxonomyLabelFor(terms, code, 'OFFER_TYPE', locale),
    });
  }

  for (const merchantId of filters.merchantIds) {
    chips.push({
      key: `merchantIds-${merchantId}`,
      kind: 'merchantIds',
      value: merchantId,
      name: labelledValue('mfgBrowse.filters.merchant', merchantId),
    });
  }

  for (const issuer of filters.issuers) {
    chips.push({
      key: `issuers-${issuer}`,
      kind: 'issuers',
      value: issuer,
      name: labelledValue('mfgBrowse.filters.issuer', issuer),
    });
  }

  for (const brandKey of filters.brandKeys) {
    chips.push({
      key: `brandKeys-${brandKey}`,
      kind: 'brandKeys',
      value: brandKey,
      name: labelledValue('mfgBrowse.filters.brand', brandKey),
    });
  }

  const query = filters.q.trim();
  if (query) {
    chips.push({
      key: 'q',
      kind: 'q',
      name: labelledValue('mfgBrowse.filters.query', query),
    });
  }

  return chips;
};

export const ActiveFilterChips = ({ filters, terms, locale, onRemove, onClearAll, showClearAll = true }: ActiveFilterChipsProps) => {
  const chips = buildActiveChips(filters, Array.isArray(terms) ? terms : [], locale);

  if (chips.length === 0) {
    return null;
  }

  return (
    <div
      className="browse-active-filters"
      role="group"
      aria-label={translate('mfgBrowse.filters.active') as string}
      data-testid="active-filter-chips"
      data-cy="active-filters"
    >
      <ul className="browse-active-filters__chips list-unstyled d-flex flex-wrap gap-2 mb-2">
        {chips.map(chip => {
          const removeLabel = translate('mfgBrowse.filters.remove', { name: chip.name }) as string;
          const valueKey = chip.value !== undefined ? String(chip.value) : '';
          return (
            <li
              key={chip.key}
              className="browse-active-filters__chip badge rounded-pill d-inline-flex align-items-center gap-1"
              data-cy={`active-chip-${chip.kind}${valueKey ? `-${valueKey}` : ''}`}
            >
              <span className="browse-active-filters__label">{chip.name}</span>
              <button
                type="button"
                className="browse-active-filters__remove btn btn-sm p-0 border-0 bg-transparent"
                aria-label={removeLabel}
                onClick={() => onRemove(chip.kind, chip.value)}
                data-cy={`active-chip-remove-${chip.kind}${valueKey ? `-${valueKey}` : ''}`}
              >
                ×
              </button>
            </li>
          );
        })}
      </ul>
      {showClearAll ? (
        <button
          type="button"
          className="browse-active-filters__clear btn btn-sm btn-link p-0"
          onClick={onClearAll}
          data-cy="active-filters-clear-all"
        >
          {translate('mfgBrowse.filters.clearAll') as string}
        </button>
      ) : null}
    </div>
  );
};

export default ActiveFilterChips;
