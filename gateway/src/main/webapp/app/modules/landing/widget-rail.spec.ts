import { beforeEach, describe, expect, it } from 'vitest';

import {
  MAX_WIDGETS,
  WIDGET_RAIL_STORAGE_KEY,
  moveWidget,
  persistWidgetRail,
  placeWidget,
  readWidgetRail,
  removeWidget,
  visibleWidgets,
  widgetSpans,
  type WidgetKind,
  type WidgetPlacement,
  type WidgetRailState,
} from './widget-rail';

const placement = (id: string, slot: number, kind: WidgetKind = 'bookmarks'): WidgetPlacement => ({
  id,
  kind,
  size: 'small',
  slot,
});

const slots = (rail: WidgetRailState): [string, number][] => rail.widgets.map(widget => [widget.id, widget.slot ?? -1] as [string, number]);

describe('widget-rail', () => {
  beforeEach(() => {
    window.localStorage.clear();
  });

  it('shifts later widgets down when one is inserted at an earlier slot', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0), placement('c', 3)] };

    const next = placeWidget(rail, placement('b', 1, 'recentlyAdded'), 1);

    expect(slots(next)).toEqual([
      ['a', 0],
      ['b', 1],
      ['c', 4],
    ]);
  });

  it('shifts later widgets back when the inserted widget is removed again', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0), placement('c', 3)] };

    const next = placeWidget(rail, placement('b', 1, 'recentlyAdded'), 1);
    const back = removeWidget(next, 'b');

    expect(slots(back)).toEqual([
      ['a', 0],
      ['c', 3],
    ]);
  });

  it('drops unknown widget kinds without leaving a hole in the visible slots', () => {
    // `legacy` is not a kind this build can render; the cast only exists to model persisted data from
    // an older release, which is exactly what the rail has to survive.
    const legacy: WidgetPlacement = { id: 'x', kind: 'legacy' as unknown as WidgetKind, size: 'small', slot: 1 };
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0), legacy, placement('c', 2, 'quickLinks')] };

    const visible = visibleWidgets(rail, ['bookmarks', 'quickLinks']);

    expect(visible.map(widget => [widget.id, widget.slot])).toEqual([
      ['a', 0],
      ['c', 1],
    ]);
  });

  it('hides every widget while preserving the stored list', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0), placement('c', 3)] };

    const hidden = { ...rail, hidden: true };

    expect(visibleWidgets(hidden, ['bookmarks'])).toEqual([]);
    expect(hidden.widgets).toHaveLength(2);
    expect(visibleWidgets({ ...hidden, hidden: false }, ['bookmarks'])).toHaveLength(2);
  });

  it('caps the rail at the maximum number of widgets', () => {
    const widgets = Array.from({ length: MAX_WIDGETS }, (_, index) => placement(`w${index}`, index));
    const rail: WidgetRailState = { version: 1, widgets };

    const next = placeWidget(rail, placement('overflow', 0, 'quickLinks'), 0);

    expect(next.widgets).toHaveLength(MAX_WIDGETS);
    expect(next.widgets.some(widget => widget.id === 'overflow')).toBe(false);
  });

  it('replaces a widget instead of duplicating it when the same id is placed twice', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0)] };

    const next = placeWidget(rail, { ...placement('a', 2), size: 'wide' }, 2);

    expect(next.widgets).toHaveLength(1);
    expect(next.widgets[0]).toMatchObject({ id: 'a', size: 'wide', slot: 2 });
  });

  it('moves a widget to the start, left, right and end of the rail', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0), placement('b', 1), placement('c', 2)] };

    expect(slots(moveWidget(rail, 'c', 'start'))).toEqual([
      ['c', 0],
      ['a', 1],
      ['b', 2],
    ]);
    expect(moveWidget(rail, 'a', 'right').widgets.find(widget => widget.id === 'a')?.slot).toBe(1);
    expect(moveWidget(rail, 'c', 'left').widgets.find(widget => widget.id === 'c')?.slot).toBe(1);
    expect(moveWidget(rail, 'a', 'end', 6).widgets.find(widget => widget.id === 'a')?.slot).toBe(6);
  });

  it('persists the rail under a versioned key and ignores other versions', () => {
    const rail: WidgetRailState = { version: 1, widgets: [placement('a', 0)], fromDefault: 'gateway' };

    persistWidgetRail(rail);

    expect(readWidgetRail().widgets).toHaveLength(1);
    expect(readWidgetRail().fromDefault).toBe('gateway');

    window.localStorage.setItem(WIDGET_RAIL_STORAGE_KEY, JSON.stringify({ version: 99, widgets: [placement('old', 0)] }));

    expect(readWidgetRail().widgets).toEqual([]);
  });

  it('skips a malformed stored entry and keeps the widgets after it', () => {
    window.localStorage.setItem(
      WIDGET_RAIL_STORAGE_KEY,
      JSON.stringify({ version: 1, widgets: [placement('a', 0), 'nonsense', placement('c', 2)] }),
    );

    expect(readWidgetRail().widgets.map(widget => widget.id)).toEqual(['a', 'c']);
  });

  it('computes Bootstrap spans and collapses a wide widget that cannot fill its row', () => {
    const spans = widgetSpans([{ type: 'card' }, { type: 'card' }, { type: 'widget', size: 'wide' }, { type: 'card' }]);

    expect(spans).toEqual(['col-12 col-md-6 col-xl-4', 'col-12 col-md-6 col-xl-4', 'col-12', 'col-12 col-md-6 col-xl-4']);
  });

  it('keeps a wide widget at eight columns when following cards fill the row', () => {
    const spans = widgetSpans([{ type: 'widget', size: 'wide' }, { type: 'card' }]);

    expect(spans).toEqual(['col-12 col-md-12 col-xl-8', 'col-12 col-md-6 col-xl-4']);
  });
});
