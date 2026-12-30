import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arTaxonomy from '../../../../i18n/ar-ly/mfg-offerTaxonomy.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enTaxonomy from '../../../../i18n/en/mfg-offerTaxonomy.json';
import type { FacetEntry, TaxonomyTerm } from '../api/types';
import FacetGroup from './FacetGroup';

const term = (
  code: string,
  parentCode: string | null,
  sortOrder: number,
  labelEn = code,
  labelAr = code,
  dimension: TaxonomyTerm['dimension'] = 'DOMAIN',
): TaxonomyTerm => ({ code, dimension, parentCode, labelEn, labelAr, sortOrder });

const TERMS: TaxonomyTerm[] = [
  term('food_drink', null, 0, 'Food & drink', 'طعام'),
  term('food_drink.grocery', 'food_drink', 1, 'Groceries', 'بقالة'),
  term('food_drink.dining', 'food_drink', 2, 'Dining', 'مطاعم'),
  term('custom_code', null, 3, 'Custom English', 'مخصص'),
];

const COUNTS: FacetEntry[] = [
  { code: 'food_drink.grocery', count: 3 },
  { code: 'custom_code', count: 0 },
];

const renderGroup = (overrides: Partial<React.ComponentProps<typeof FacetGroup>> = {}) =>
  render(
    <FacetGroup
      titleKey="mfgBrowse.filters.domain"
      dimension="DOMAIN"
      terms={TERMS}
      counts={COUNTS}
      selected={[]}
      onToggle={vi.fn()}
      locale="en"
      idPrefix="domain"
      {...overrides}
    />,
  );

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enTaxonomy });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arTaxonomy });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('FacetGroup', () => {
  it('renders zero-count terms visible but disabled and counts labels as checkboxes', () => {
    renderGroup();

    expect(screen.getByRole('group', { name: translate('mfgBrowse.filters.domain') as string })).toBeTruthy();

    const grocery = screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement;
    const root = screen.getByRole('checkbox', { name: 'Food & drink' }) as HTMLInputElement;
    const custom = screen.getByRole('checkbox', { name: 'Custom English' }) as HTMLInputElement;

    expect(grocery.id).toBe('domain-food_drink.grocery');
    expect(document.querySelector('label[for="domain-food_drink.grocery"]')?.textContent).toBe('Groceries');
    expect(grocery.disabled).toBe(false);
    expect(grocery.checked).toBe(false);
    expect(root.disabled).toBe(true);
    expect(custom.disabled).toBe(true);

    const groceryCount = document.querySelector('[data-cy="facet-count-domain-food_drink.grocery"]');
    expect(groceryCount?.textContent).toBe('3');
    const zeroCount = document.querySelector('[data-cy="facet-count-domain-custom_code"]');
    expect(zeroCount?.textContent).toContain('0');
    expect(zeroCount?.textContent).toContain(translate('mfgBrowse.filters.disabledHint') as string);
  });

  it('uses Arabic term labels from the locale and falls back to API labels when a translation is missing', () => {
    TranslatorContext.setLocale('ar-ly');
    renderGroup({ locale: 'ar-ly' });

    const groceryLabel = arTaxonomy.mfgApp.OfferTaxonomy.food_drink.grocery;
    expect(screen.getByRole('checkbox', { name: groceryLabel })).toBeTruthy();
    expect(screen.getByRole('checkbox', { name: 'مخصص' })).toBeTruthy();
  });

  it('parent toggle selects all descendants and reports checkbox state', () => {
    const onToggle = vi.fn();
    const terms: TaxonomyTerm[] = [
      term('root', null, 0, 'Root'),
      term('root.child1', 'root', 1, 'Child 1'),
      term('root.child2', 'root', 2, 'Child 2'),
    ];
    const counts: FacetEntry[] = [
      { code: 'root', count: 2 },
      { code: 'root.child1', count: 1 },
      { code: 'root.child2', count: 1 },
    ];
    const { rerender } = render(
      <FacetGroup
        titleKey="mfgBrowse.filters.domain"
        dimension="DOMAIN"
        terms={terms}
        counts={counts}
        selected={[]}
        onToggle={onToggle}
        locale="en"
        idPrefix="domain"
      />,
    );

    const root = screen.getByRole('checkbox', { name: 'Root' }) as HTMLInputElement;
    expect(root.getAttribute('data-descendants')).toBe('2');
    fireEvent.click(root);
    expect(onToggle).toHaveBeenCalledWith('root');

    rerender(
      <FacetGroup
        titleKey="mfgBrowse.filters.domain"
        dimension="DOMAIN"
        terms={terms}
        counts={counts}
        selected={['root', 'root.child1', 'root.child2']}
        onToggle={onToggle}
        locale="en"
        idPrefix="domain"
      />,
    );

    for (const name of ['Root', 'Child 1', 'Child 2']) {
      expect((screen.getByRole('checkbox', { name }) as HTMLInputElement).checked).toBe(true);
    }

    fireEvent.click(screen.getByRole('checkbox', { name: 'Child 2' }));
    expect(onToggle).toHaveBeenLastCalledWith('root.child2');
  });
});
