import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { OfferSummary } from '../api/types';
import OfferMap, { resolveMapStyle } from './OfferMap';

const mapMock = vi.hoisted(() => {
  interface FitBoundsCall {
    bounds: [[number, number], [number, number]];
    options?: Record<string, unknown>;
  }

  interface FakeMapInstance {
    container: HTMLElement;
    options: Record<string, unknown>;
    easeToCalls: Record<string, unknown>[];
    fitBoundsCalls: FitBoundsCall[];
    removed: boolean;
  }

  interface FakeMarkerInstance {
    element: HTMLElement;
    options: Record<string, unknown>;
    lngLat: [number, number] | null;
    removed: boolean;
    map: FakeMapInstance | null;
  }

  const maps: FakeMapInstance[] = [];
  const markers: FakeMarkerInstance[] = [];
  const state = { throwOnInit: false };

  class FakeMap implements FakeMapInstance {
    container!: HTMLElement;
    options: Record<string, unknown>;
    easeToCalls: Record<string, unknown>[] = [];
    fitBoundsCalls: FitBoundsCall[] = [];
    removed = false;

    constructor(options: Record<string, unknown>) {
      if (state.throwOnInit) {
        throw new Error('Map initialization failed');
      }
      this.options = options;
      this.container = options.container as HTMLElement;
      maps.push(this);
    }

    easeTo(options: Record<string, unknown>) {
      this.easeToCalls.push(options);
      return this;
    }

    fitBounds(bounds: [[number, number], [number, number]], options?: Record<string, unknown>) {
      this.fitBoundsCalls.push({ bounds, options });
      return this;
    }

    remove() {
      this.removed = true;
    }

    addControl() {
      return this;
    }

    on() {
      return this;
    }

    getContainer() {
      return this.container;
    }
  }

  class FakeMarker implements FakeMarkerInstance {
    element: HTMLElement;
    options: Record<string, unknown>;
    lngLat: [number, number] | null = null;
    removed = false;
    map: FakeMapInstance | null = null;

    constructor(options: Record<string, unknown>) {
      this.options = options;
      this.element = options.element as HTMLElement;
      markers.push(this);
    }

    setLngLat(lngLat: [number, number]) {
      this.lngLat = lngLat;
      return this;
    }

    addTo(map: FakeMapInstance) {
      this.map = map;
      map.container.appendChild(this.element);
      return this;
    }

    remove() {
      this.removed = true;
      this.element.remove();
      this.map = null;
      return this;
    }
  }

  return { maps, markers, state, FakeMap, FakeMarker };
});

vi.mock('maplibre-gl', () => ({
  Map: mapMock.FakeMap,
  Marker: mapMock.FakeMarker,
}));

type WatchSuccess = (position: { coords: { latitude: number; longitude: number; heading?: number | null } }) => void;
type WatchError = (error: { code: number }) => void;

const createGeolocationMock = () => {
  const callbacks: { success: WatchSuccess | null; error: WatchError | null } = { success: null, error: null };
  const watchPosition = vi.fn((success: WatchSuccess, error: WatchError) => {
    callbacks.success = success;
    callbacks.error = error;
    return 42;
  });
  const clearWatch = vi.fn();
  return { watchPosition, clearWatch, callbacks };
};

const installGeolocation = (mock: ReturnType<typeof createGeolocationMock>) => {
  Object.defineProperty(navigator, 'geolocation', {
    value: { watchPosition: mock.watchPosition, clearWatch: mock.clearWatch },
    configurable: true,
  });
};

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Pinned Offer',
  titleAr: 'عرض',
  category: 'DINING',
  channel: 'BRANCH',
  sourceUrl: 'https://example.test/offer',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  branchLatitude: 24.71,
  branchLongitude: 46.61,
  ...overrides,
});

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const offersWithPins: OfferSummary[] = [
  makeOffer({ id: 1, titleEn: 'Pinned Offer', channel: 'BRANCH', branchLatitude: 24.71, branchLongitude: 46.61 }),
  makeOffer({ id: 2, titleEn: 'Online Offer', channel: 'ONLINE', branchLatitude: 24.72, branchLongitude: 46.62 }),
  makeOffer({ id: 3, titleEn: 'Missing Latitude', channel: 'BRANCH', branchLatitude: null, branchLongitude: 46.63 }),
  makeOffer({ id: 4, titleEn: 'Missing Longitude', channel: 'BRANCH', branchLatitude: 24.74, branchLongitude: null }),
];

let geolocation = createGeolocationMock();

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.setLocale('en');
  mapMock.state.throwOnInit = false;
  mapMock.maps.length = 0;
  mapMock.markers.length = 0;
  Object.defineProperty(globalThis, 'MAPTILER_KEY', { value: '', writable: true, configurable: true });
  geolocation = createGeolocationMock();
  installGeolocation(geolocation);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  TranslatorContext.setLocale('en');
});

describe('resolveMapStyle', () => {
  it('returns the OSM raster style when the key is empty or blank', () => {
    const style = resolveMapStyle('');
    expect(style).toEqual({
      version: 8,
      sources: {
        osm: {
          type: 'raster',
          tiles: ['https://tile.openstreetmap.org/{z}/{x}/{y}.png'],
          tileSize: 256,
          attribution: '© OpenStreetMap contributors',
        },
      },
      layers: [{ id: 'osm', type: 'raster', source: 'osm' }],
    });
    expect(resolveMapStyle('   ')).toEqual(style);
  });

  it('returns an encoded MapTiler style URL for a non-empty key', () => {
    expect(resolveMapStyle('  abc/123+xyz  ')).toBe('https://api.maptiler.com/maps/streets-v2/style.json?key=abc%2F123%2Bxyz');
  });
});

describe('OfferMap map initialization', () => {
  it('initializes MapLibre with the centre, zoom and OSM style when key empty', () => {
    render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(byCy('offer-map')).toBeTruthy();
    expect(byCy('offer-map-canvas')).toBeTruthy();
    expect(mapMock.maps).toHaveLength(1);
    expect(mapMock.maps[0].options.center).toEqual([46.7, 24.7]);
    expect(mapMock.maps[0].options.zoom).toBe(12);
    expect(mapMock.maps[0].options.style).toEqual(resolveMapStyle(''));
    expect(mapMock.maps[0].container).toBe(byCy('offer-map-canvas'));
  });

  it('renders the unavailable fallback when MapLibre init throws', () => {
    mapMock.state.throwOnInit = true;

    render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(mapMock.maps).toHaveLength(0);
    expect(byCy('offer-map-unavailable').textContent).toBe('Map unavailable');
  });
});

describe('OfferMap pins and popup', () => {
  it('creates pins only for non-online offers with both branch coordinates', () => {
    const { rerender } = render(<OfferMap offers={offersWithPins} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    const pins = document.querySelectorAll('[data-cy="offer-map-pin"]');
    expect(pins).toHaveLength(1);
    const pin = pins[0] as HTMLElement;
    expect(pin.getAttribute('data-offer-id')).toBe('1');
    expect(pin.classList.contains('offer-map__pin')).toBe(true);
    expect(pin.getAttribute('aria-label')).toBe('Offer: Pinned Offer');
    const pinMarker = mapMock.markers.find(marker => marker.element === pin);
    expect(pinMarker?.lngLat).toEqual([46.61, 24.71]);

    rerender(
      <OfferMap
        offers={[makeOffer({ id: 2, channel: 'ONLINE', branchLatitude: 24.72, branchLongitude: 46.62 })]}
        centre={{ lat: 24.7, lon: 46.7 }}
        locale="en"
        onOpen={vi.fn()}
      />,
    );
    expect(document.querySelectorAll('[data-cy="offer-map-pin"]')).toHaveLength(0);
  });

  it('opens the popup from a pin, forwards onOpen from the result card and closes with the close button', () => {
    const onOpen = vi.fn();
    render(<OfferMap offers={offersWithPins} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={onOpen} />);

    expect(document.querySelector('[data-cy="offer-map-popup"]')).toBeNull();
    fireEvent.click(byCy('offer-map-pin'));

    const popup = byCy('offer-map-popup');
    expect(popup).toBeTruthy();
    expect(screen.getByText('Pinned Offer')).toBeTruthy();
    expect(popup.querySelector('[data-cy="result-card"]')).toBeTruthy();

    fireEvent.click(byCy('result-card'));
    expect(onOpen).toHaveBeenCalledWith(1);

    fireEvent.click(byCy('offer-map-popup-close'));
    expect(document.querySelector('[data-cy="offer-map-popup"]')).toBeNull();
  });

  it('exposes the popup as a translated dialog, focuses the close button and closes on Escape', () => {
    render(<OfferMap offers={offersWithPins} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    fireEvent.click(byCy('offer-map-pin'));

    const popup = byCy('offer-map-popup');
    expect(popup.getAttribute('role')).toBe('dialog');
    expect(popup.getAttribute('aria-label')).toBe('Offer: Pinned Offer');
    const closeButton = byCy('offer-map-popup-close');
    expect(document.activeElement).toBe(closeButton);

    fireEvent.keyDown(document, { key: 'Enter' });
    expect(byCy('offer-map-popup')).toBeTruthy();

    fireEvent.keyDown(document, { key: 'Escape' });
    expect(document.querySelector('[data-cy="offer-map-popup"]')).toBeNull();
  });
});

describe('OfferMap geolocation', () => {
  it('starts watchPosition, shows the vehicle marker on success and clears the watch on unmount', () => {
    const { unmount } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(geolocation.watchPosition).toHaveBeenCalledTimes(1);
    expect(geolocation.watchPosition.mock.calls[0][0]).toBeTypeOf('function');
    expect(geolocation.watchPosition.mock.calls[0][1]).toBeTypeOf('function');
    expect(document.querySelector('[data-cy="offer-map-vehicle"]')).toBeNull();

    act(() => {
      geolocation.callbacks.success?.({ coords: { latitude: 24.55, longitude: 46.44 } });
    });

    const vehicle = byCy('offer-map-vehicle');
    expect(vehicle.classList.contains('offer-map__vehicle')).toBe(true);
    expect(vehicle.getAttribute('aria-label')).toBe('Your location');
    const vehicleMarker = mapMock.markers.find(marker => marker.element === vehicle);
    expect(vehicleMarker?.lngLat).toEqual([46.44, 24.55]);

    unmount();
    expect(geolocation.clearWatch).toHaveBeenCalledWith(42);
  });

  it('does not create a vehicle marker when geolocation fails or is denied', () => {
    const { unmount } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    act(() => {
      geolocation.callbacks.error?.({ code: 1 });
    });

    expect(document.querySelector('[data-cy="offer-map-vehicle"]')).toBeNull();
    unmount();
    expect(geolocation.clearWatch).toHaveBeenCalledWith(42);
  });

  it('uses the reported heading for the vehicle rotation and heading style', () => {
    render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    act(() => {
      geolocation.callbacks.success?.({ coords: { latitude: 24.55, longitude: 46.44, heading: 90 } });
    });

    const vehicle = byCy('offer-map-vehicle');
    expect(vehicle.classList.contains('offer-map__vehicle')).toBe(true);
    expect(vehicle.classList.contains('offer-map__vehicle--heading')).toBe(true);
    expect(vehicle.getAttribute('role')).toBe('img');
    expect(vehicle.getAttribute('aria-label')).toBe('Your location');
    const vehicleMarker = mapMock.markers.find(marker => marker.element === vehicle);
    expect(vehicleMarker?.options.rotation).toBe(90);
  });

  it('falls back to rotation 0 without the heading class when heading is absent or NaN', () => {
    const { rerender } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    act(() => {
      geolocation.callbacks.success?.({ coords: { latitude: 24.55, longitude: 46.44 } });
    });
    const withoutHeading = byCy('offer-map-vehicle');
    expect(withoutHeading.classList.contains('offer-map__vehicle--heading')).toBe(false);
    expect(mapMock.markers.find(marker => marker.element === withoutHeading)?.options.rotation).toBe(0);

    rerender(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);
    act(() => {
      geolocation.callbacks.success?.({ coords: { latitude: 24.56, longitude: 46.45, heading: Number.NaN } });
    });
    const withNaN = byCy('offer-map-vehicle');
    expect(withNaN.classList.contains('offer-map__vehicle--heading')).toBe(false);
    expect(mapMock.markers.find(marker => marker.element === withNaN)?.options.rotation).toBe(0);
  });

  it('ignores late watchPosition callbacks after unmount', () => {
    const { unmount } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);
    const success = geolocation.callbacks.success;
    const error = geolocation.callbacks.error;

    unmount();
    act(() => {
      success?.({ coords: { latitude: 24.55, longitude: 46.44, heading: 45 } });
      error?.({ code: 1 });
    });

    expect(document.querySelector('[data-cy="offer-map-vehicle"]')).toBeNull();
    expect(mapMock.markers).toHaveLength(0);
  });

  it('does not crash or render an error when geolocation is missing or watchPosition throws', () => {
    Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
    const missing = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);
    expect(byCy('offer-map')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-map-vehicle"]')).toBeNull();
    missing.unmount();

    Object.defineProperty(navigator, 'geolocation', {
      value: {
        watchPosition: vi.fn(() => {
          throw new Error('geolocation blocked');
        }),
        clearWatch: vi.fn(),
      },
      configurable: true,
    });
    render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);
    expect(byCy('offer-map')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-map-vehicle"]')).toBeNull();
  });
});

describe('OfferMap recenter, centre updates and cleanup', () => {
  it('recenters on the vehicle when available, otherwise on the prop centre', () => {
    render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(mapMock.maps[0].easeToCalls).toHaveLength(0);
    expect(byCy('offer-map-recenter').getAttribute('aria-label')).toBe('Recentre map');

    fireEvent.click(byCy('offer-map-recenter'));
    expect(mapMock.maps[0].easeToCalls).toEqual([{ center: [46.7, 24.7] }]);

    act(() => {
      geolocation.callbacks.success?.({ coords: { latitude: 24.1, longitude: 46.2 } });
    });
    fireEvent.click(byCy('offer-map-recenter'));
    expect(mapMock.maps[0].easeToCalls[1]).toEqual({ center: [46.2, 24.1] });
  });

  it('updates the map view when the centre prop changes after init', () => {
    const { rerender } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(mapMock.maps[0].easeToCalls).toHaveLength(0);
    rerender(<OfferMap offers={[]} centre={{ lat: 26.2, lon: 50.1 }} locale="en" onOpen={vi.fn()} />);
    expect(mapMock.maps[0].easeToCalls).toEqual([{ center: [50.1, 26.2] }]);
  });

  it('removes the map instance on unmount', () => {
    const { unmount } = render(<OfferMap offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />);

    expect(mapMock.maps[0].removed).toBe(false);
    unmount();
    expect(mapMock.maps[0].removed).toBe(true);
  });
});

describe('OfferMap radius camera fitting', () => {
  const centre = { lat: 24.7, lon: 46.7 };
  const spanOf = (bounds: [[number, number], [number, number]]) => ({
    lonSpan: bounds[1][0] - bounds[0][0],
    latSpan: bounds[1][1] - bounds[0][1],
  });

  it('fits bounds around the centre and radius on mount when radiusMetres is supplied', () => {
    render(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} radiusMetres={10_000} />);

    const fitCalls = mapMock.maps[0].fitBoundsCalls;
    expect(fitCalls).toHaveLength(1);
    const [[west, south], [east, north]] = fitCalls[0].bounds;
    expect((west + east) / 2).toBeCloseTo(centre.lon, 2);
    expect((south + north) / 2).toBeCloseTo(centre.lat, 2);
    const { lonSpan, latSpan } = spanOf(fitCalls[0].bounds);
    // 10 km each side of the centre is roughly 0.18 degrees of latitude and slightly more longitude at this latitude.
    expect(latSpan).toBeGreaterThan(0.17);
    expect(latSpan).toBeLessThan(0.19);
    expect(lonSpan).toBeGreaterThan(latSpan);
    expect(lonSpan).toBeLessThan(0.22);
    expect(fitCalls[0].options).toEqual(expect.objectContaining({ padding: expect.any(Number) }));
  });

  it('zooms out when radiusMetres increases and zooms in when it decreases', () => {
    const { rerender } = render(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} radiusMetres={10_000} />);
    const initial = mapMock.maps[0].fitBoundsCalls[0].bounds;

    rerender(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} radiusMetres={25_000} />);
    expect(mapMock.maps[0].fitBoundsCalls).toHaveLength(2);
    const widened = mapMock.maps[0].fitBoundsCalls[1].bounds;
    expect(spanOf(widened).latSpan).toBeGreaterThan(spanOf(initial).latSpan);
    expect(spanOf(widened).lonSpan).toBeGreaterThan(spanOf(initial).lonSpan);

    rerender(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} radiusMetres={10_000} />);
    expect(mapMock.maps[0].fitBoundsCalls).toHaveLength(3);
    const narrowed = mapMock.maps[0].fitBoundsCalls[2].bounds;
    expect(spanOf(narrowed).latSpan).toBeLessThan(spanOf(widened).latSpan);
    expect(spanOf(narrowed).lonSpan).toBeLessThan(spanOf(widened).lonSpan);
    expect(spanOf(narrowed).latSpan).toBeCloseTo(spanOf(initial).latSpan, 6);
  });

  it('fits bounds around the new centre instead of calling easeTo when radiusMetres is valid', () => {
    const { rerender } = render(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} radiusMetres={10_000} />);

    rerender(<OfferMap offers={[]} centre={{ lat: 26.2, lon: 50.1 }} locale="en" onOpen={vi.fn()} radiusMetres={10_000} />);
    const fitCalls = mapMock.maps[0].fitBoundsCalls;
    expect(fitCalls).toHaveLength(2);
    const [[west, south], [east, north]] = fitCalls[1].bounds;
    expect((west + east) / 2).toBeCloseTo(50.1, 2);
    expect((south + north) / 2).toBeCloseTo(26.2, 2);
    expect(mapMock.maps[0].easeToCalls).toHaveLength(0);
  });

  it('keeps centre-only easeTo behaviour when radiusMetres is absent or invalid', () => {
    const { rerender } = render(<OfferMap offers={[]} centre={centre} locale="en" onOpen={vi.fn()} />);
    expect(mapMock.maps[0].fitBoundsCalls).toHaveLength(0);
    expect(mapMock.maps[0].easeToCalls).toHaveLength(0);

    rerender(<OfferMap offers={[]} centre={{ lat: 26.2, lon: 50.1 }} locale="en" onOpen={vi.fn()} />);
    expect(mapMock.maps[0].fitBoundsCalls).toHaveLength(0);
    expect(mapMock.maps[0].easeToCalls).toEqual([{ center: [50.1, 26.2] }]);

    rerender(<OfferMap offers={[]} centre={{ lat: 26.2, lon: 50.1 }} locale="en" onOpen={vi.fn()} radiusMetres={0} />);
    expect(mapMock.maps[0].fitBoundsCalls).toHaveLength(0);
  });
});
