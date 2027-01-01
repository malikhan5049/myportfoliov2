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
  it('renders zero-count terms visible and enabled, counts labels as checkboxes and omits the disabled hint', () => {
    renderGroup();

    expect(screen.getByRole('group', { name: translate('mfgBrowse.filters.domain') as string })).toBeTruthy();

    const grocery = screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement;
    const root = screen.getByRole('checkbox', { name: 'Food & drink' }) as HTMLInputElement;
    const custom = screen.getByRole('checkbox', { name: 'Custom English' }) as HTMLInputElement;

    expect(grocery.id).toBe('domain-food_drink.grocery');
    expect(document.querySelector('label[for="domain-food_drink.grocery"]')?.textContent).toBe('Groceries');
    expect(grocery.disabled).toBe(false);
    expect(grocery.checked).toBe(false);
    expect(root.disabled).toBe(false);
    expect(custom.disabled).toBe(false);
    expect(custom.checked).toBe(false);

    const groceryCount = document.querySelector('[data-cy="facet-count-domain-food_drink.grocery"]');
    expect(groceryCount?.textContent).toBe('3');
    const zeroCount = document.querySelector('[data-cy="facet-count-domain-custom_code"]');
    expect(zeroCount?.textContent).toBe('0');
    expect(zeroCount?.textContent).not.toContain(translate('mfgBrowse.filters.disabledHint') as string);
  });

  it('enables and selects a zero-count facet when toggled', () => {
    const onToggle = vi.fn();
    const { rerender } = renderGroup({ onToggle });

    const custom = screen.getByRole('checkbox', { name: 'Custom English' }) as HTMLInputElement;
    expect(custom.disabled).toBe(false);
    fireEvent.click(custom);
    expect(onToggle).toHaveBeenCalledWith('custom_code');
    expect(custom.checked).toBe(false);

    rerender(
      <FacetGroup
        titleKey="mfgBrowse.filters.domain"
        dimension="DOMAIN"
        terms={TERMS}
        counts={COUNTS}
        selected={['custom_code']}
        onToggle={onToggle}
        locale="en"
        idPrefix="domain"
      />,
    );

    const selected = screen.getByRole('checkbox', { name: 'Custom English' }) as HTMLInputElement;
    expect(selected.disabled).toBe(false);
    expect(selected.checked).toBe(true);
    expect(selected.closest('.browse-facet-group__row')?.textContent).toContain('0');
  });

  it('checks selected checkboxes and keeps child rows without highlighting the row or setting aria-current', () => {
    renderGroup({ selected: ['food_drink', 'food_drink.grocery'] });

    const rootCheckbox = screen.getByRole('checkbox', { name: 'Food & drink' }) as HTMLInputElement;
    const groceryCheckbox = screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement;
    const diningCheckbox = screen.getByRole('checkbox', { name: 'Dining' }) as HTMLInputElement;
    const rootRow = rootCheckbox.closest('.browse-facet-group__row');
    const groceryRow = groceryCheckbox.closest('.browse-facet-group__row');
    const diningRow = diningCheckbox.closest('.browse-facet-group__row');

    expect(rootCheckbox.checked).toBe(true);
    expect(groceryCheckbox.checked).toBe(true);
    expect(diningCheckbox.checked).toBe(false);

    expect(rootRow?.classList.contains('browse-facet-group__row--child')).toBe(false);
    expect(groceryRow?.classList.contains('browse-facet-group__row--child')).toBe(true);
    expect(diningRow?.classList.contains('browse-facet-group__row--child')).toBe(true);

    for (const row of document.querySelectorAll('.browse-facet-group__row')) {
      expect(row.classList.contains('browse-facet-group__row--selected')).toBe(false);
      expect(row.hasAttribute('aria-current')).toBe(false);
    }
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
