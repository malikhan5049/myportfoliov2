import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import InsightBarChart, { type InsightEntry } from './InsightBarChart';

const TEN_ENTRIES: InsightEntry[] = [
  { key: 'b1', label: 'Bank 1', count: 100 },
  { key: 'b2', label: 'Bank 2', count: 90 },
  { key: 'b3', label: 'Bank 3', count: 80 },
  { key: 'b4', label: 'Bank 4', count: 70 },
  { key: 'b5', label: 'Bank 5', count: 60 },
  { key: 'b6', label: 'Bank 6', count: 50 },
  { key: 'b7', label: 'Bank 7', count: 40 },
  { key: 'b8', label: 'Bank 8', count: 30 },
  { key: 'b9', label: 'Bank 9', count: 20 },
  { key: 'b10', label: 'Bank 10', count: 10 },
];

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('InsightBarChart', () => {
  it('shows top 8 entries plus Other with always-visible numeric labels', () => {
    render(<InsightBarChart titleKey="mfgBrowse.insights.banks" entries={TEN_ENTRIES} onSelect={vi.fn()} />);

    const bars = screen.getAllByTestId('insight-bar');
    expect(bars).toHaveLength(9);
    expect(bars.map(bar => within(bar).getByTestId('insight-bar-value').textContent)).toEqual([
      '100',
      '90',
      '80',
      '70',
      '60',
      '50',
      '40',
      '30',
      '30',
    ]);
    expect(bars[0].textContent).toContain('Bank 1');
    expect(bars[7].textContent).toContain('Bank 8');
    expect(bars[8].textContent).toContain('Other');

    expect(screen.getByRole('heading', { level: 3, name: 'Banks' })).toBeTruthy();
    expect(screen.getByRole('group', { name: 'Banks by offer count' })).toBeTruthy();
    expect((bars[0].querySelector('.insight-chart__fill') as HTMLElement).style.width).toBe('100%');
    expect((bars[1].querySelector('.insight-chart__fill') as HTMLElement).style.width).toBe('90%');
    expect(bars[0].tagName).toBe('BUTTON');
    expect(bars[8].tagName).toBe('DIV');
  });

  it('sorts equal counts by label ascending', () => {
    const entries: InsightEntry[] = [
      { key: 'z', label: 'Zeta', count: 5 },
      { key: 'a', label: 'Alpha', count: 5 },
      { key: 'm', label: 'Mid', count: 9 },
    ];
    render(<InsightBarChart titleKey="mfgBrowse.insights.banks" entries={entries} />);

    const bars = screen.getAllByTestId('insight-bar');
    expect(bars[0].textContent).toContain('Mid');
    expect(bars[1].textContent).toContain('Alpha');
    expect(bars[2].textContent).toContain('Zeta');
    expect(bars[0].tagName).toBe('DIV');
  });

  it('renders an accessible table alternative and invokes onSelect for non-Other bars', () => {
    const onSelect = vi.fn();
    render(<InsightBarChart titleKey="mfgBrowse.insights.banks" entries={TEN_ENTRIES} onSelect={onSelect} />);

    const table = screen.getByRole('table', { name: 'Banks data table' });
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(10);
    expect(
      within(rows[0])
        .getAllByRole('columnheader')
        .map(cell => cell.textContent),
    ).toEqual(['Label', 'Offers']);
    expect(within(rows[1]).getByRole('rowheader').textContent).toBe('Bank 1');
    expect(within(rows[1]).getByRole('cell').textContent).toBe('100');
    expect(within(rows[9]).getByRole('rowheader').textContent).toBe('Other');
    expect(within(rows[9]).getByRole('cell').textContent).toBe('30');

    const bars = screen.getAllByTestId('insight-bar');
    fireEvent.click(bars[0]);
    expect(onSelect).toHaveBeenCalledTimes(1);
    expect(onSelect).toHaveBeenCalledWith('b1');

    onSelect.mockClear();
    fireEvent.click(bars[8]);
    expect(onSelect).not.toHaveBeenCalled();

    expect(bars[0].tagName).toBe('BUTTON');
    expect(bars[0].getAttribute('type')).toBe('button');
  });

  it('renders a non-clickable Other row without onSelect and shows empty state gracefully', () => {
    render(<InsightBarChart titleKey="mfgBrowse.insights.stores" entries={TEN_ENTRIES} />);
    const bars = screen.getAllByTestId('insight-bar');
    expect(bars).toHaveLength(9);
    expect(bars.every(bar => bar.tagName === 'DIV')).toBe(true);

    cleanup();
    render(<InsightBarChart titleKey="mfgBrowse.insights.categories" entries={[]} onSelect={vi.fn()} />);
    expect(screen.queryAllByTestId('insight-bar')).toHaveLength(0);
    expect(screen.getByText('No offers yet')).toBeTruthy();
  });
});
