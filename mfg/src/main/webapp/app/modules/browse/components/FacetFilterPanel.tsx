import React, { useCallback, useEffect, useRef } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';

import type { FacetCounts, TaxonomyTerm } from '../api/types';
import { hasActiveFilters, type BrowseFilters } from '../browse-filters';
import ActiveFilterChips from './ActiveFilterChips';
import FacetGroup from './FacetGroup';

export interface FacetFilterPanelProps {
  terms: TaxonomyTerm[];
  facets: FacetCounts;
  filters: BrowseFilters;
  onToggleCategory: (code: string) => void;
  onToggleOfferType: (code: string) => void;
  onRemoveFilter: (kind: keyof BrowseFilters, value?: string | number) => void;
  onClearAll: () => void;
  locale: string;
  open?: boolean;
  onClose?: () => void;
  showActiveChips?: boolean;
}

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

export const FacetFilterPanel = ({
  terms,
  facets,
  filters,
  onToggleCategory,
  onToggleOfferType,
  onRemoveFilter,
  onClearAll,
  locale,
  open = false,
  onClose,
  showActiveChips = true,
}: FacetFilterPanelProps) => {
  const isDrawer = typeof onClose === 'function';
  const dialogRef = useRef<HTMLDivElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  const requestClose = useCallback(() => {
    onCloseRef.current?.();
  }, []);

  useEffect(() => {
    if (!isDrawer || !open || typeof document === 'undefined') {
      return undefined;
    }

    const previouslyFocused = document.activeElement as HTMLElement | null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onCloseRef.current?.();
        return;
      }
      if (event.key !== 'Tab') {
        return;
      }
      const dialog = dialogRef.current;
      if (!dialog) {
        return;
      }
      const focusables = Array.from(dialog.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR));
      if (focusables.length === 0) {
        event.preventDefault();
        dialog.focus();
        return;
      }
      const first = focusables[0];
      const last = focusables[focusables.length - 1];
      const active = document.activeElement;
      if (event.shiftKey) {
        if (active === first || active === dialog || !dialog.contains(active)) {
          event.preventDefault();
          last.focus();
        }
      } else if (active === last || active === dialog || !dialog.contains(active)) {
        event.preventDefault();
        first.focus();
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      if (previouslyFocused && typeof previouslyFocused.focus === 'function') {
        previouslyFocused.focus();
      }
    };
  }, [isDrawer, open]);

  const termList = Array.isArray(terms) ? terms : [];
  const domainTerms = termList.filter(term => term.dimension === 'DOMAIN');
  const offerTypeTerms = termList.filter(term => term.dimension === 'OFFER_TYPE');
  const domainCounts = Array.isArray(facets?.domain) ? facets.domain : [];
  const offerTypeCounts = Array.isArray(facets?.offerType) ? facets.offerType : [];
  const applied = {
    category: filters.category,
    offerTypes: filters.offerTypes,
    merchantIds: filters.merchantIds,
    issuers: filters.issuers,
  };

  const content = (
    <div className="browse-facet-panel" data-testid="facet-filter-panel">
      <div className="browse-facet-panel__header d-flex align-items-center justify-content-between gap-2 mb-2">
        <h2 className="h6 mb-0">{translate('mfgBrowse.filters.title') as string}</h2>
        {isDrawer ? (
          <button
            ref={closeButtonRef}
            type="button"
            className="btn btn-sm btn-outline-secondary browse-facet-panel__close"
            aria-label={translate('mfgBrowse.filters.close') as string}
            onClick={requestClose}
            data-cy="filters-close"
          >
            ×
          </button>
        ) : null}
      </div>

      <FacetGroup
        titleKey="mfgBrowse.filters.domain"
        dimension="DOMAIN"
        terms={domainTerms}
        counts={domainCounts}
        selected={filters.category}
        onToggle={onToggleCategory}
        locale={locale}
        idPrefix="domain"
      />
      <FacetGroup
        titleKey="mfgBrowse.filters.offerType"
        dimension="OFFER_TYPE"
        terms={offerTypeTerms}
        counts={offerTypeCounts}
        selected={filters.offerTypes}
        onToggle={onToggleOfferType}
        locale={locale}
        idPrefix="offer-type"
      />

      {showActiveChips ? (
        <ActiveFilterChips
          filters={filters}
          terms={termList}
          applied={applied}
          locale={locale}
          onRemove={onRemoveFilter}
          onClearAll={onClearAll}
          showClearAll={false}
        />
      ) : null}

      <div className="browse-facet-panel__actions mt-3">
        <Button
          type="button"
          variant="outline-secondary"
          size="sm"
          disabled={!hasActiveFilters(filters)}
          onClick={onClearAll}
          data-cy="filters-clear-all"
        >
          {translate('mfgBrowse.filters.clearAll') as string}
        </Button>
      </div>
    </div>
  );

  if (isDrawer) {
    if (!open) {
      return null;
    }
    return (
      <div className="browse-facet-drawer" data-testid="facet-filter-drawer">
        <div className="browse-facet-drawer__backdrop" aria-hidden="true" onClick={requestClose} />
        <div
          ref={dialogRef}
          id="browse-mobile-filters"
          className="browse-facet-drawer__dialog"
          role="dialog"
          aria-modal="true"
          aria-label={translate('mfgBrowse.filters.title') as string}
          tabIndex={-1}
          data-cy="filters-dialog"
        >
          {content}
        </div>
      </div>
    );
  }

  return content;
};

export default FacetFilterPanel;
