import React from 'react';
import { useSelector } from 'react-redux';
import { translate } from 'react-jhipster';

import type { TimingAnswerView, TimingReasonCode } from '../../browse/api/types';

export interface TimingBadgeProps {
  timing: TimingAnswerView;
  className?: string;
}

const TIMING_REASON_KEYS: Record<TimingReasonCode, string> = {
  SALE_SEASON_ACTIVE: 'mfgCalendar.timing.reason.SALE_SEASON_ACTIVE',
  SALE_SEASON_UPCOMING: 'mfgCalendar.timing.reason.SALE_SEASON_UPCOMING',
  OFFER_WINDOW_CURRENT: 'mfgCalendar.timing.reason.OFFER_WINDOW_CURRENT',
  OFFER_WINDOW_NEXT: 'mfgCalendar.timing.reason.OFFER_WINDOW_NEXT',
  NO_SIGNAL: 'mfgCalendar.timing.reason.NO_SIGNAL',
};

const CONFIDENCE_KEYS: Record<TimingAnswerView['confidence'], string> = {
  HIGH: 'mfgCalendar.timing.confidence.HIGH',
  MEDIUM: 'mfgCalendar.timing.confidence.MEDIUM',
  LOW: 'mfgCalendar.timing.confidence.LOW',
};

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

/** Picks the season name in the active locale, falling back to the other locale before the season key. */
export const localizedSeasonName = (
  seasonNameEn?: string | null,
  seasonNameAr?: string | null,
  locale = 'en',
  seasonKey?: string | null,
): string => {
  const english = clean(seasonNameEn);
  const arabic = clean(seasonNameAr);
  const isArabic = (locale ?? '').toLowerCase().startsWith('ar');
  const localized = isArabic ? arabic || english : english || arabic;
  return localized || clean(seasonKey);
};

export const TimingBadge = ({ timing, className }: TimingBadgeProps) => {
  const locale = useSelector<{ locale?: { currentLocale?: string } }, string>(state => state.locale?.currentLocale || 'en');

  const answerKey =
    timing.answer === 'BUY_NOW'
      ? 'mfgCalendar.timing.answer.buyNow'
      : timing.answer === 'WAIT_UNTIL'
        ? 'mfgCalendar.timing.answer.waitUntil'
        : 'mfgCalendar.timing.answer.unknown';
  const answerText =
    timing.answer === 'WAIT_UNTIL'
      ? translate(answerKey, { date: clean(timing.waitUntil) || clean(timing.evaluatedOn) })
      : translate(answerKey);

  const reasonKey = TIMING_REASON_KEYS[timing.reasonCode] ?? TIMING_REASON_KEYS.NO_SIGNAL;
  const seasonName = localizedSeasonName(timing.seasonNameEn, timing.seasonNameAr, locale, timing.seasonKey);
  const reasonText = translate(reasonKey, { season: seasonName });

  const confidenceKey = CONFIDENCE_KEYS[timing.confidence] ?? CONFIDENCE_KEYS.LOW;
  const confidenceText = translate(confidenceKey);

  const classes = ['timing-badge', `timing-badge--${(timing.answer ?? 'UNKNOWN').toLowerCase()}`, className].filter(Boolean).join(' ');

  return (
    <span
      className={classes}
      data-cy="timing-badge"
      data-answer={timing.answer}
      data-reason={timing.reasonCode}
      data-confidence={timing.confidence}
    >
      <span className="timing-badge__answer" data-cy="timing-answer">
        {answerText}
      </span>{' '}
      <span className="timing-badge__reason" data-cy="timing-reason">
        {reasonText}
      </span>{' '}
      <span className="timing-badge__confidence" data-cy="timing-confidence">
        {confidenceText}
      </span>
    </span>
  );
};

export default TimingBadge;
