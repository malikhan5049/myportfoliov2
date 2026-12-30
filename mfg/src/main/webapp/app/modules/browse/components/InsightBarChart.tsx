import React from 'react';
import { translate } from 'react-jhipster';

export interface InsightEntry {
  key: string;
  label: string;
  count: number;
}

export interface InsightBarChartProps {
  titleKey: string;
  entries: InsightEntry[];
  onSelect?: (key: string) => void;
}

const TOP_ENTRIES = 8;
const OTHER_KEY = '__other__';

export const rankInsightEntries = (entries: InsightEntry[], otherLabel: string): InsightEntry[] => {
  const sorted = [...entries].sort((left, right) => right.count - left.count || left.label.localeCompare(right.label));
  if (sorted.length <= TOP_ENTRIES) {
    return sorted;
  }
  const top = sorted.slice(0, TOP_ENTRIES);
  const otherCount = sorted.slice(TOP_ENTRIES).reduce((sum, entry) => sum + entry.count, 0);
  return [...top, { key: OTHER_KEY, label: otherLabel, count: otherCount }];
};

export const InsightBarChart = ({ titleKey, entries, onSelect }: InsightBarChartProps) => {
  const title = translate(titleKey) as string;
  const otherLabel = translate('mfgBrowse.insights.other') as string;
  const ranked = rankInsightEntries(entries, otherLabel);
  const maxCount = ranked.reduce((max, entry) => Math.max(max, entry.count), 0) || 1;
  const chartLabel = translate('mfgBrowse.insights.chartAria', { title }) as string;
  const caption = translate('mfgBrowse.insights.tableCaption', { title }) as string;
  const columnLabel = translate('mfgBrowse.insights.columnLabel') as string;
  const columnCount = translate('mfgBrowse.insights.columnCount') as string;
  const emptyLabel = translate('mfgBrowse.insights.empty') as string;

  return (
    <section className="insight-chart" role="group" aria-label={chartLabel} data-testid="insight-chart" data-chart={titleKey}>
      <h3 className="insight-chart__title h6">{title}</h3>
      {ranked.length === 0 ? (
        <p className="insight-chart__empty text-body-secondary mb-0">{emptyLabel}</p>
      ) : (
        <div className="insight-chart__bars">
          {ranked.map(entry => {
            const isOther = entry.key === OTHER_KEY;
            const selectable = Boolean(onSelect) && !isOther;
            const width = `${(entry.count / maxCount) * 100}%`;
            const inner = (
              <>
                <span className="insight-chart__label">{entry.label}</span>
                <span className="insight-chart__value" data-testid="insight-bar-value">
                  {entry.count}
                </span>
                <span className="insight-chart__track" aria-hidden="true">
                  <span className="insight-chart__fill" style={{ width }} />
                </span>
              </>
            );
            return selectable ? (
              <button
                key={entry.key}
                type="button"
                className="insight-chart__bar insight-chart__bar--selectable"
                data-testid="insight-bar"
                data-insight-key={entry.key}
                onClick={() => onSelect?.(entry.key)}
              >
                {inner}
              </button>
            ) : (
              <div key={entry.key} className="insight-chart__bar" data-testid="insight-bar" data-insight-key={entry.key}>
                {inner}
              </div>
            );
          })}
        </div>
      )}
      <table className="visually-hidden" data-testid="insight-table">
        <caption>{caption}</caption>
        <thead>
          <tr>
            <th scope="col">{columnLabel}</th>
            <th scope="col">{columnCount}</th>
          </tr>
        </thead>
        <tbody>
          {ranked.map(entry => (
            <tr key={entry.key}>
              <th scope="row">{entry.label}</th>
              <td>{entry.count}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
};

export default InsightBarChart;
