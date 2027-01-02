import React, { useState } from 'react';
import { translate } from 'react-jhipster';

import type { OfferInsights as OfferInsightsModel, TaxonomyTerm } from '../api/types';
import type { InsightFilterItem, InsightFilterKind } from '../browse-filters';
import { resolveTaxonomyLabel } from '../taxonomy';
import InsightBarChart from './InsightBarChart';

export interface OfferInsightsProps {
  insights: OfferInsightsModel | null;
  locale: string;
  terms?: TaxonomyTerm[];
  onApplyFilter: (kind: InsightFilterKind, item: InsightFilterItem) => void;
}

export const OfferInsights = ({ insights, locale, terms, onApplyFilter }: OfferInsightsProps) => {
  const [expanded, setExpanded] = useState(true);

  if (!insights) {
    return null;
  }

  const title = translate('mfgBrowse.insights.title') as string;
  const scopeLabel = translate('mfgBrowse.insights.catalogueScope') as string;
  const totalLabel = translate('mfgBrowse.insights.totalOffers', { count: insights.totalOffers }) as string;
  const toggleLabel = translate(expanded ? 'mfgBrowse.insights.collapse' : 'mfgBrowse.insights.expand') as string;

  const taxonomyLabel = (code: string, dimension: 'DOMAIN' | 'OFFER_TYPE'): string => {
    const term = terms?.find(item => item.code === code && item.dimension === dimension) ?? terms?.find(item => item.code === code);
    return resolveTaxonomyLabel(term ?? { code, dimension }, locale);
  };

  const storeLabel = (store: OfferInsightsModel['stores'][number]): string => {
    const localized = (locale === 'ar-ly' ? store.nameAr || store.nameEn : store.nameEn || store.nameAr)?.trim();
    return localized || store.brandKey?.trim() || store.merchantSlug?.trim() || String(store.merchantId);
  };

  const bankEntries = insights.banks.map(bank => ({ key: bank.issuer, label: bank.issuer, count: bank.offerCount }));
  const storeEntries = insights.stores.map(store => ({
    key: String(store.merchantId),
    label: storeLabel(store),
    count: store.offerCount,
  }));
  const categoryEntries = insights.categories.map(category => ({
    key: category.code,
    label: taxonomyLabel(category.code, 'DOMAIN'),
    count: category.offerCount,
  }));
  const offerTypeEntries = insights.offerTypes.map(offerType => ({
    key: offerType.code,
    label: taxonomyLabel(offerType.code, 'OFFER_TYPE'),
    count: offerType.offerCount,
  }));

  const handleStoreSelect = (key: string) => {
    const store = insights.stores.find(item => String(item.merchantId) === key);
    if (store) {
      onApplyFilter('store', { brandKey: store.brandKey ?? null, merchantId: store.merchantId });
    }
  };

  return (
    <section className="offer-insights" aria-labelledby="offer-insights-title" data-testid="offer-insights">
      <div className="offer-insights__header">
        <h2 id="offer-insights-title" className="offer-insights__title h5 mb-0">
          {title}
        </h2>
        <p className="offer-insights__total text-body-secondary mb-0" data-testid="offer-insights-total">
          {totalLabel}
        </p>
        <p className="offer-insights__scope text-body-secondary small mb-0" data-testid="offer-insights-scope">
          {scopeLabel}
        </p>
        <button
          type="button"
          className="btn btn-link btn-sm offer-insights__toggle"
          aria-expanded={expanded}
          aria-controls="offer-insights-body"
          onClick={() => setExpanded(current => !current)}
          data-cy="insights-toggle"
        >
          {toggleLabel}
        </button>
      </div>
      {expanded ? (
        <div id="offer-insights-body" className="offer-insights__grid">
          <InsightBarChart
            titleKey="mfgBrowse.insights.banks"
            entries={bankEntries}
            onSelect={key => onApplyFilter('bank', { issuer: key })}
          />
          <InsightBarChart titleKey="mfgBrowse.insights.stores" entries={storeEntries} onSelect={handleStoreSelect} />
          <InsightBarChart
            titleKey="mfgBrowse.insights.categories"
            entries={categoryEntries}
            onSelect={key => onApplyFilter('category', { code: key })}
          />
          <InsightBarChart
            titleKey="mfgBrowse.insights.offerTypes"
            entries={offerTypeEntries}
            onSelect={key => onApplyFilter('offerType', { code: key })}
          />
        </div>
      ) : null}
    </section>
  );
};

export default OfferInsights;
