import { describe, expect, it } from 'vitest';
import arPlan from '../../../i18n/ar-ly/mfgPlan.json';
import enPlan from '../../../i18n/en/mfgPlan.json';
import { commitmentKindKey, commitmentStatusKey, formatAmount, formatDateTime, outcomeLabelKey, savingsGradeKey } from './plan-format';

const lookup = (bundle: unknown, key: string): unknown =>
  key
    .split('.')
    .reduce<unknown>((node, part) => (node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined), bundle);

describe('plan formatting', () => {
  it('formats SAR amounts for the active locale', () => {
    expect(formatAmount(245.5, 'en')).toBe(
      new Intl.NumberFormat('en', { style: 'currency', currency: 'SAR', minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(245.5),
    );
    expect(formatAmount('245.5', 'en')).toBe(formatAmount(245.5, 'en'));
    expect(formatAmount(null, 'en')).toBe(formatAmount(0, 'en'));
    expect(formatAmount(245.5, 'ar-ly')).not.toBe(formatAmount(245.5, 'en'));
    expect(formatAmount(245.5, 'ar-ly')).toContain('ر.س');
  });

  it('formats dates in the active locale and handles empty/invalid input', () => {
    expect(formatDateTime('2026-11-01T10:00:00', 'en')).toBe('1 Nov 2026, 10:00');
    expect(formatDateTime('2026-11-01T10:00:00', 'ar-ly')).toContain('نوفمبر');
    expect(formatDateTime(null, 'en')).toBe('');
    expect(formatDateTime('', 'en')).toBe('');
    expect(formatDateTime('not-a-date', 'en')).toBe('');
  });

  it('maps known enum values to i18n keys and leaves unknowns unmapped', () => {
    expect(commitmentKindKey('PLAN')).toBe('mfgPlan.commitment.kind.PLAN');
    expect(commitmentKindKey('OCCASION')).toBe('mfgPlan.commitment.kind.OCCASION');
    expect(commitmentKindKey('WATCH')).toBe('mfgPlan.commitment.kind.WATCH');
    expect(commitmentKindKey('OTHER')).toBeUndefined();
    expect(commitmentStatusKey('ACTIVE')).toBe('mfgPlan.commitment.status.ACTIVE');
    expect(commitmentStatusKey('OPEN')).toBe('mfgPlan.commitment.status.OPEN');
    expect(commitmentStatusKey('DRAFT')).toBe('mfgPlan.commitment.status.DRAFT');
    expect(commitmentStatusKey('PAUSED')).toBeUndefined();
    expect(savingsGradeKey('VERIFIED')).toBe('mfgPlan.ledger.grade.VERIFIED');
    expect(savingsGradeKey('SELF_REPORTED')).toBe('mfgPlan.ledger.grade.SELF_REPORTED');
    expect(savingsGradeKey('OTHER')).toBeUndefined();
    expect(outcomeLabelKey('USED')).toBe('mfgPlan.item.confirmedUsed');
    expect(outcomeLabelKey('NOT_USED')).toBe('mfgPlan.item.confirmedNotUsed');
    expect(outcomeLabelKey('LAPSED')).toBe('mfgPlan.item.confirmedLapsed');
  });

  it('resolves every mapped label key in both locale bundles', () => {
    const keys = [
      ...['PLAN', 'OCCASION', 'WATCH'].map(commitmentKindKey),
      ...['ACTIVE', 'OPEN', 'DRAFT'].map(commitmentStatusKey),
      ...['VERIFIED', 'SELF_REPORTED'].map(savingsGradeKey),
      ...(['USED', 'NOT_USED', 'LAPSED'] as const).map(outcomeLabelKey),
    ];
    for (const key of keys) {
      expect(key, 'missing mapping').toBeTruthy();
      expect(typeof lookup(enPlan, key!), `en ${key}`).toBe('string');
      expect(typeof lookup(arPlan, key!), `ar-ly ${key}`).toBe('string');
    }
  });
});
