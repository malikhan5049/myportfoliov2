import dayjs from 'dayjs';
import 'app/config/dayjs';
import type { CommitmentOutcome } from './api/plan-api';

const CURRENCY = 'SAR';
const DATE_TIME_FORMAT = 'D MMM YYYY, HH:mm';

export const formatAmount = (amount: number | string | null | undefined, locale = 'en'): string =>
  new Intl.NumberFormat(locale || 'en', {
    style: 'currency',
    currency: CURRENCY,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number(amount ?? 0));

export const formatDateTime = (value: string | null | undefined, locale = 'en'): string => {
  if (!value) return '';
  const date = dayjs(value);
  if (!date.isValid()) return '';
  return date.locale(locale || 'en').format(DATE_TIME_FORMAT);
};

const KIND_KEYS: Record<string, string> = {
  PLAN: 'mfgPlan.commitment.kind.PLAN',
  OCCASION: 'mfgPlan.commitment.kind.OCCASION',
  WATCH: 'mfgPlan.commitment.kind.WATCH',
};

const STATUS_KEYS: Record<string, string> = {
  ACTIVE: 'mfgPlan.commitment.status.ACTIVE',
  OPEN: 'mfgPlan.commitment.status.OPEN',
  DRAFT: 'mfgPlan.commitment.status.DRAFT',
};

const GRADE_KEYS: Record<string, string> = {
  VERIFIED: 'mfgPlan.ledger.grade.VERIFIED',
  SELF_REPORTED: 'mfgPlan.ledger.grade.SELF_REPORTED',
};

const OUTCOME_KEYS: Record<CommitmentOutcome, string> = {
  USED: 'mfgPlan.item.confirmedUsed',
  NOT_USED: 'mfgPlan.item.confirmedNotUsed',
  LAPSED: 'mfgPlan.item.confirmedLapsed',
};

export const commitmentKindKey = (kind: string): string | undefined => KIND_KEYS[kind];
export const commitmentStatusKey = (status: string): string | undefined => STATUS_KEYS[status];
export const savingsGradeKey = (grade: string): string | undefined => GRADE_KEYS[grade];
export const outcomeLabelKey = (outcome: CommitmentOutcome): string => OUTCOME_KEYS[outcome];
