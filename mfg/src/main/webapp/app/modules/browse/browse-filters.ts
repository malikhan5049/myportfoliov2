import type { TaxonomyTerm } from './api/types';

export interface BrowseFilters {
  category: string[];
  offerTypes: string[];
  merchantIds: number[];
  issuers: string[];
  brandKeys: string[];
  q: string;
}

export type InsightFilterKind = 'bank' | 'store' | 'category' | 'offerType';

export interface InsightFilterItem {
  issuer?: string;
  merchantId?: number;
  brandKey?: string | null;
  code?: string;
}

export const emptyFilters = (): BrowseFilters => ({
  category: [],
  offerTypes: [],
  merchantIds: [],
  issuers: [],
  brandKeys: [],
  q: '',
});

export const hasActiveFilters = (filters: BrowseFilters): boolean =>
  filters.category.length > 0 ||
  filters.offerTypes.length > 0 ||
  filters.merchantIds.length > 0 ||
  filters.issuers.length > 0 ||
  filters.brandKeys.length > 0 ||
  filters.q.trim().length > 0;

export const toggleValue = <T>(list: T[], value: T): T[] => (list.includes(value) ? list.filter(item => item !== value) : [...list, value]);

export const withDescendants = (code: string, terms: TaxonomyTerm[]): string[] => {
  const codes: string[] = [code];
  const queue: string[] = [code];
  while (queue.length > 0) {
    const current = queue.shift() as string;
    for (const term of terms) {
      if (term.parentCode === current && !codes.includes(term.code)) {
        codes.push(term.code);
        queue.push(term.code);
      }
    }
  }
  return codes;
};

const toggleExpanded = (selected: string[], code: string, terms?: TaxonomyTerm[]): string[] => {
  const codes = withDescendants(code, terms ?? []);
  if (selected.includes(code)) {
    return selected.filter(item => !codes.includes(item));
  }
  return [...selected, ...codes.filter(item => !selected.includes(item))];
};

export const toggleCategory = (filters: BrowseFilters, code: string, terms: TaxonomyTerm[]): BrowseFilters => ({
  ...filters,
  category: toggleExpanded(filters.category, code, terms),
});

export const toggleOfferType = (filters: BrowseFilters, code: string, terms?: TaxonomyTerm[]): BrowseFilters => ({
  ...filters,
  offerTypes: toggleExpanded(filters.offerTypes, code, terms),
});

export const removeFilter = (filters: BrowseFilters, kind: keyof BrowseFilters, value?: string | number): BrowseFilters => {
  if (kind === 'q') {
    return { ...filters, q: '' };
  }

  const current = filters[kind];
  const next =
    value === undefined
      ? []
      : (current as (string | number)[]).filter(item =>
          kind === 'merchantIds' ? Number(item) !== Number(value) : String(item) !== String(value),
        );

  return { ...filters, [kind]: next } as BrowseFilters;
};

export const clearAllFilters = (): BrowseFilters => emptyFilters();

export const filtersToSearchParams = (filters: BrowseFilters): URLSearchParams => {
  const params = new URLSearchParams();
  const appendList = (key: string, values: (string | number)[]): void => {
    if (values.length > 0) {
      params.set(key, values.join(','));
    }
  };

  appendList('category', filters.category);
  appendList('offerTypes', filters.offerTypes);
  appendList('merchantIds', filters.merchantIds.map(String));
  appendList('issuers', filters.issuers);
  appendList('brandKeys', filters.brandKeys);

  const q = filters.q.trim();
  if (q) {
    params.set('q', q);
  }

  return params;
};

const parseCsv = (value: string | null): string[] => {
  if (!value) {
    return [];
  }
  const seen = new Set<string>();
  const parsed: string[] = [];
  for (const part of value.split(',')) {
    const trimmed = part.trim();
    if (trimmed && !seen.has(trimmed)) {
      seen.add(trimmed);
      parsed.push(trimmed);
    }
  }
  return parsed;
};

const parseNumericCsv = (value: string | null): number[] => {
  if (!value) {
    return [];
  }
  const seen = new Set<number>();
  const parsed: number[] = [];
  for (const part of value.split(',')) {
    const trimmed = part.trim();
    if (!trimmed) {
      continue;
    }
    const num = Number(trimmed);
    if (Number.isFinite(num) && !seen.has(num)) {
      seen.add(num);
      parsed.push(num);
    }
  }
  return parsed;
};

export const filtersFromSearchParams = (params: URLSearchParams): BrowseFilters => ({
  category: parseCsv(params.get('category')),
  offerTypes: parseCsv(params.get('offerTypes')),
  merchantIds: parseNumericCsv(params.get('merchantIds')),
  issuers: parseCsv(params.get('issuers')),
  brandKeys: parseCsv(params.get('brandKeys')),
  q: params.get('q')?.trim() ?? '',
});

export const applyInsightFilter = (filters: BrowseFilters, kind: InsightFilterKind, item: InsightFilterItem): BrowseFilters => {
  switch (kind) {
    case 'bank': {
      const issuer = item.issuer?.trim();
      return issuer ? { ...filters, issuers: [issuer] } : filters;
    }
    case 'store': {
      const brandKey = item.brandKey?.trim();
      if (brandKey) {
        return { ...filters, brandKeys: [brandKey], merchantIds: [] };
      }
      return item.merchantId !== undefined ? { ...filters, merchantIds: [item.merchantId], brandKeys: [] } : filters;
    }
    case 'category': {
      const code = item.code?.trim();
      return code ? { ...filters, category: [code] } : filters;
    }
    case 'offerType': {
      const code = item.code?.trim();
      return code ? { ...filters, offerTypes: [code] } : filters;
    }
    default:
      return filters;
  }
};
