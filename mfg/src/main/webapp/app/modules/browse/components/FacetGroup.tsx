import React from 'react';
import { translate } from 'react-jhipster';

import type { FacetEntry, TaxonomyDimension, TaxonomyTerm } from '../api/types';
import { withDescendants } from '../browse-filters';
import { resolveTaxonomyLabel } from '../taxonomy';

export interface FacetGroupProps {
  titleKey: string;
  dimension: TaxonomyDimension;
  terms: TaxonomyTerm[];
  counts: FacetEntry[];
  selected: string[];
  onToggle: (code: string) => void;
  locale: string;
  idPrefix: string;
}

const sortTerms = (terms: TaxonomyTerm[]): TaxonomyTerm[] => [...terms].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));

export const FacetGroup = ({ titleKey, dimension, terms, counts, selected, onToggle, locale, idPrefix }: FacetGroupProps) => {
  const legendId = `${idPrefix}-group-label`;
  const termList = Array.isArray(terms) ? terms : [];
  const countList = Array.isArray(counts) ? counts : [];
  const dimensionTerms = termList.filter(term => term.dimension === dimension);
  const countByCode = new Map<string, number>(countList.map(entry => [entry.code, entry.count]));
  const termCodes = new Set(dimensionTerms.map(term => term.code));

  const childrenByParent = new Map<string, TaxonomyTerm[]>();
  const roots: TaxonomyTerm[] = [];
  for (const term of dimensionTerms) {
    const parentCode = term.parentCode ?? null;
    if (parentCode && termCodes.has(parentCode)) {
      const siblings = childrenByParent.get(parentCode) ?? [];
      siblings.push(term);
      childrenByParent.set(parentCode, siblings);
    } else {
      roots.push(term);
    }
  }

  const renderTerm = (term: TaxonomyTerm, depth: number): React.ReactNode => {
    const count = countByCode.get(term.code) ?? 0;
    const checked = selected.includes(term.code);
    const disabled = count === 0 && !checked;
    const checkboxId = `${idPrefix}-${term.code}`;
    const label = resolveTaxonomyLabel(term, locale);
    const children = sortTerms(childrenByParent.get(term.code) ?? []);
    const descendantCount = withDescendants(term.code, dimensionTerms).length - 1;

    return (
      <li key={term.code} className="browse-facet-group__item">
        <div className={depth > 0 ? 'browse-facet-group__row browse-facet-group__row--child' : 'browse-facet-group__row'}>
          <input
            id={checkboxId}
            type="checkbox"
            className="form-check-input"
            checked={checked}
            disabled={disabled}
            onChange={() => onToggle(term.code)}
            data-cy={`facet-${idPrefix}-${term.code}`}
            data-descendants={descendantCount}
          />
          <label className="form-check-label browse-facet-group__label" htmlFor={checkboxId}>
            {label}
          </label>
          <span className="browse-facet-group__count badge" data-cy={`facet-count-${idPrefix}-${term.code}`}>
            {count}
            {disabled ? <span className="visually-hidden"> {translate('mfgBrowse.filters.disabledHint') as string}</span> : null}
          </span>
        </div>
        {children.length > 0 ? (
          <ul className="browse-facet-group__children list-unstyled ms-3 mb-0">{children.map(child => renderTerm(child, depth + 1))}</ul>
        ) : null}
      </li>
    );
  };

  return (
    <div className="browse-facet-group" role="group" aria-labelledby={legendId} data-cy={`facet-group-${idPrefix}`}>
      <h3 id={legendId} className="h6 browse-facet-group__title">
        {translate(titleKey) as string}
      </h3>
      <ul className="browse-facet-group__list list-unstyled mb-0">{sortTerms(roots).map(root => renderTerm(root, 0))}</ul>
    </div>
  );
};

export default FacetGroup;
