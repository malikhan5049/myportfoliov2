/**
 * Versioned widget rail: the pure placement arithmetic behind the landing widgets.
 *
 * The rail mirrors daily.dev's feed widgets (see the design spec): a widget occupies the `slot` of the
 * service card whose place it takes, so inserting shifts later slots by one and removing shifts them back.
 * The stored list is the write base; {@link visibleWidgets} derives what this build can actually render, so a
 * widget kind that disappeared from a release never leaves an empty grid cell.
 */

export type WidgetKind = 'recentlyAdded' | 'bookmarks' | 'quickLinks' | 'gettingStarted';

export type WidgetSize = 'small' | 'tall' | 'wide';

export type WidgetPlacement = {
  id: string;
  kind: WidgetKind;
  size: WidgetSize;
  config?: Record<string, unknown>;
  v?: number;
  slot?: number;
};

export type WidgetRailState = {
  version: number;
  widgets: WidgetPlacement[];
  hidden?: boolean;
  fromDefault?: string;
};

export type WidgetMoveDirection = 'start' | 'left' | 'right' | 'end';

/** Bump when the persisted shape changes; older payloads are then ignored rather than migrated. */
export const WIDGET_RAIL_VERSION = 1;

/** Where the rail is persisted (`localStorage`, phase 1 — server-side preferences are deferred). */
export const WIDGET_RAIL_STORAGE_KEY = 'portfolio-widget-rail';

/** Maximum number of placed widgets, matching the design spec. */
export const MAX_WIDGETS = 12;

/** Every widget kind this build can render; only these can be seated. */
export const WIDGET_KINDS: WidgetKind[] = ['recentlyAdded', 'bookmarks', 'quickLinks', 'gettingStarted'];

export const WIDGET_SIZES: WidgetSize[] = ['small', 'tall', 'wide'];

/** Bootstrap column spans: a normal cell is a third of the row at `xl`, a wide one is two thirds. */
export const WIDGET_SMALL_SPAN = 'col-12 col-md-6 col-xl-4';
export const WIDGET_WIDE_SPAN = 'col-12 col-md-12 col-xl-8';
export const WIDGET_FULL_SPAN = 'col-12';

export type WidgetSpanEntry = { type: 'card' | 'widget'; size?: WidgetSize };

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null;

const isWidgetKind = (value: unknown): value is WidgetKind => typeof value === 'string' && WIDGET_KINDS.includes(value as WidgetKind);

const isWidgetSize = (value: unknown): value is WidgetSize => typeof value === 'string' && WIDGET_SIZES.includes(value as WidgetSize);

const slotOf = (widget: WidgetPlacement): number => {
  const slot = widget.slot;
  return typeof slot === 'number' && Number.isFinite(slot) && slot >= 0 ? Math.trunc(slot) : 0;
};

const sortBySlot = (widgets: WidgetPlacement[]): WidgetPlacement[] => [...widgets].sort((left, right) => slotOf(left) - slotOf(right));

const withWidgets = (rail: WidgetRailState, widgets: WidgetPlacement[]): WidgetRailState => ({
  ...rail,
  version: WIDGET_RAIL_VERSION,
  widgets: sortBySlot(widgets),
});

/** Empty rail used when nothing (usable) has been stored yet. */
export const emptyWidgetRail = (): WidgetRailState => ({ version: WIDGET_RAIL_VERSION, widgets: [] });

/** Inserts a widget at `slot`, pushing every widget at or after that slot one position down. */
const insertWidget = (rail: WidgetRailState, widget: WidgetPlacement, slot: number): WidgetRailState => {
  const shifted = rail.widgets.map(current => (slotOf(current) >= slot ? { ...current, slot: slotOf(current) + 1 } : current));
  return withWidgets(rail, [...shifted, { ...widget, slot }]);
};

/** Places (or re-places) a widget at `slot`; the rail never grows past {@link MAX_WIDGETS}. */
export function placeWidget(rail: WidgetRailState, widget: WidgetPlacement, slot: number): WidgetRailState {
  const target = Math.max(0, Math.trunc(slot));
  const exists = rail.widgets.some(current => current.id === widget.id);
  if (!exists && rail.widgets.length >= MAX_WIDGETS) {
    return rail;
  }
  // Replacing an existing widget frees its old slot first, so the arithmetic matches a remove + insert.
  const base = exists ? removeWidget(rail, widget.id) : rail;
  return insertWidget(base, widget, target);
}

/** Removes a widget and pulls every later widget one position back. */
export function removeWidget(rail: WidgetRailState, id: string): WidgetRailState {
  const target = rail.widgets.find(widget => widget.id === id);
  if (!target) {
    return rail;
  }
  const removedSlot = slotOf(target);
  const remaining = rail.widgets
    .filter(widget => widget.id !== id)
    .map(widget => (slotOf(widget) > removedSlot ? { ...widget, slot: slotOf(widget) - 1 } : widget));
  return withWidgets(rail, remaining);
}

/** Moves a widget one step (or to either end of the rail); `itemCount` is the number of loaded cards. */
export function moveWidget(rail: WidgetRailState, id: string, direction: WidgetMoveDirection, itemCount = 0): WidgetRailState {
  const widget = rail.widgets.find(current => current.id === id);
  if (!widget) {
    return rail;
  }

  const current = slotOf(widget);
  const endSlot = Math.max(current, Math.max(0, Math.trunc(itemCount)));
  const target =
    direction === 'start' ? 0 : direction === 'left' ? Math.max(0, current - 1) : direction === 'right' ? current + 1 : endSlot;

  if (target === current) {
    return rail;
  }

  return insertWidget(removeWidget(rail, id), widget, target);
}

/**
 * The widgets this build can render, in slot order. Unavailable kinds are dropped and the surviving slots are
 * re-based by the number of dropped widgets before them, so the grid never gains an empty cell where the
 * missing widget used to sit. A hidden rail renders nothing while keeping the stored list untouched.
 */
export function visibleWidgets(rail: WidgetRailState, availableKinds: WidgetKind[]): WidgetPlacement[] {
  if (rail.hidden) {
    return [];
  }

  const available = new Set<WidgetKind>(availableKinds);
  const visible: WidgetPlacement[] = [];
  let dropped = 0;

  for (const widget of sortBySlot(rail.widgets)) {
    if (!available.has(widget.kind)) {
      dropped += 1;
      continue;
    }
    visible.push({ ...widget, slot: Math.max(0, slotOf(widget) - dropped) });
  }

  return visible;
}

/** Defensive parse of anything read back from storage; anything unexpected degrades to an empty rail. */
const normalizeRail = (value: unknown): WidgetRailState => {
  if (!isRecord(value) || value.version !== WIDGET_RAIL_VERSION || !Array.isArray(value.widgets)) {
    return emptyWidgetRail();
  }

  const seen = new Set<string>();
  const widgets: WidgetPlacement[] = [];
  for (const candidate of value.widgets) {
    if (widgets.length >= MAX_WIDGETS) {
      break;
    }
    if (!isRecord(candidate)) {
      // One malformed entry (hand-edited payload, retired shape) must not drop the widgets stored after it.
      continue;
    }
    const { id, kind, size } = candidate;
    if (typeof id !== 'string' || !id || seen.has(id) || !isWidgetKind(kind) || !isWidgetSize(size)) {
      continue;
    }
    const slot = typeof candidate.slot === 'number' && Number.isFinite(candidate.slot) ? Math.max(0, Math.trunc(candidate.slot)) : 0;
    const config = isRecord(candidate.config) ? candidate.config : undefined;
    seen.add(id);
    widgets.push({ id, kind, size, slot, config });
  }

  return {
    version: WIDGET_RAIL_VERSION,
    widgets: sortBySlot(widgets),
    hidden: value.hidden === true,
    fromDefault: typeof value.fromDefault === 'string' ? value.fromDefault : undefined,
  };
};

/** Reads the persisted rail; a missing, corrupt or older payload yields an empty rail. */
export function readWidgetRail(): WidgetRailState {
  try {
    const raw = window.localStorage.getItem(WIDGET_RAIL_STORAGE_KEY);
    return raw ? normalizeRail(JSON.parse(raw)) : emptyWidgetRail();
  } catch {
    return emptyWidgetRail();
  }
}

/** Writes the rail; storage can be unavailable (private mode/quota) and the in-memory rail still applies. */
export function persistWidgetRail(rail: WidgetRailState): void {
  try {
    window.localStorage.setItem(WIDGET_RAIL_STORAGE_KEY, JSON.stringify({ ...rail, version: WIDGET_RAIL_VERSION }));
  } catch {
    // A missing persistence layer only costs the next visit's placements, never the current render.
  }
}

/**
 * Bootstrap column classes for the flattened card/widget grid, in render order.
 *
 * At `xl` a normal cell occupies 4 of 12 columns and a wide widget 8. A wide widget that cannot fill the
 * remainder of the current row would otherwise leave a hole, so it collapses to a single full-width column
 * (the design spec's "wide widget lands last in a row" case).
 */
export function widgetSpans(entries: WidgetSpanEntry[]): string[] {
  let used = 0;

  return entries.map((entry, index) => {
    const isWide = entry.type === 'widget' && entry.size === 'wide';

    if (!isWide) {
      if (used + 4 > 12) {
        used = 0;
      }
      used += 4;
      return WIDGET_SMALL_SPAN;
    }

    if (used > 0 && used + 8 > 12) {
      used = 0;
      return WIDGET_FULL_SPAN;
    }

    if (used === 0 && index === entries.length - 1) {
      used = 12;
      return WIDGET_FULL_SPAN;
    }

    used += 8;
    return WIDGET_WIDE_SPAN;
  });
}
