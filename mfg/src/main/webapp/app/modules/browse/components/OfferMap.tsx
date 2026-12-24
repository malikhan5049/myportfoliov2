import React, { useEffect, useMemo, useRef, useState } from 'react';
import { translate } from 'react-jhipster';
import { Map as MapLibreMap, Marker } from 'maplibre-gl';
import type { GeoJSONSource } from 'maplibre-gl';
import type { StyleSpecification } from '@maplibre/maplibre-gl-style-spec';
import 'maplibre-gl/dist/maplibre-gl.css';

import type { Coordinates, OfferSummary } from '../api/types';
import { displayLocalized } from '../display-text';
import { ResultCard } from './ResultCard';
import './offer-map.scss';

export interface OfferMapProps {
  offers: OfferSummary[];
  centre: Coordinates;
  locale: string;
  onOpen: (id: number) => void;
  radiusMetres?: number;
}

type PinnedOffer = OfferSummary & { branchLatitude: number; branchLongitude: number };
type VehiclePosition = Coordinates & { heading: number | null };

const MAP_ZOOM = 12;
const EARTH_RADIUS_M = 6371000;
const RADIUS_CIRCLE_STEPS = 64;
const RADIUS_SOURCE_ID = 'offer-map-radius';
const RADIUS_LAYER_ID = 'offer-map-radius-layer';
const FIT_BOUNDS_OPTIONS = { padding: 40, maxZoom: 16, duration: 400 };

export const OSM_MAP_STYLE: StyleSpecification = {
  version: 8,
  sources: {
    osm: {
      type: 'raster',
      tiles: ['https://tile.openstreetmap.org/{z}/{x}/{y}.png'],
      tileSize: 256,
      attribution: '© OpenStreetMap contributors',
    },
  },
  layers: [
    {
      id: 'osm',
      type: 'raster',
      source: 'osm',
    },
  ],
};

export const resolveMapStyle = (key: string): string | StyleSpecification => {
  const trimmed = (key ?? '').trim();
  if (!trimmed) {
    return OSM_MAP_STYLE;
  }
  return `https://api.maptiler.com/maps/streets-v2/style.json?key=${encodeURIComponent(trimmed)}`;
};

const destinationPoint = (centre: Coordinates, bearingDegrees: number, distanceMetres: number): [number, number] => {
  const angularDistance = distanceMetres / EARTH_RADIUS_M;
  const bearing = (bearingDegrees * Math.PI) / 180;
  const lat1 = (centre.lat * Math.PI) / 180;
  const lon1 = (centre.lon * Math.PI) / 180;
  const lat2 = Math.asin(Math.sin(lat1) * Math.cos(angularDistance) + Math.cos(lat1) * Math.sin(angularDistance) * Math.cos(bearing));
  const lon2 =
    lon1 +
    Math.atan2(Math.sin(bearing) * Math.sin(angularDistance) * Math.cos(lat1), Math.cos(angularDistance) - Math.sin(lat1) * Math.sin(lat2));
  return [(lon2 * 180) / Math.PI, (lat2 * 180) / Math.PI];
};

export const radiusCirclePolygon = (centre: Coordinates, radiusMetres: number): [number, number][] => {
  const ring: [number, number][] = [];
  for (let step = 0; step <= RADIUS_CIRCLE_STEPS; step += 1) {
    ring.push(destinationPoint(centre, (step / RADIUS_CIRCLE_STEPS) * 360, radiusMetres));
  }
  return ring;
};

export const radiusBounds = (centre: Coordinates, radiusMetres: number): [[number, number], [number, number]] => {
  const north = destinationPoint(centre, 0, radiusMetres);
  const east = destinationPoint(centre, 90, radiusMetres);
  const south = destinationPoint(centre, 180, radiusMetres);
  const west = destinationPoint(centre, 270, radiusMetres);
  return [
    [west[0], south[1]],
    [east[0], north[1]],
  ];
};

const hasValidRadius = (radiusMetres: number | undefined): radiusMetres is number =>
  radiusMetres != null && Number.isFinite(radiusMetres) && radiusMetres > 0;

const isPinnedOffer = (offer: OfferSummary): offer is PinnedOffer =>
  offer.channel !== 'ONLINE' && offer.branchLatitude != null && offer.branchLongitude != null;

const resolveMapTilerKey = (): string => (typeof MAPTILER_KEY === 'string' ? MAPTILER_KEY : '');

export const OfferMap = ({ offers, centre, locale, onOpen, radiusMetres }: OfferMapProps) => {
  const canvasRef = useRef<HTMLDivElement | null>(null);
  const initialCentreRef = useRef(centre);
  const lastCentreRef = useRef(centre);
  const lastRadiusRef = useRef<number | undefined>(undefined);
  const [map, setMap] = useState<MapLibreMap | null>(null);
  const [unavailable, setUnavailable] = useState(false);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [vehicle, setVehicle] = useState<VehiclePosition | null>(null);

  const pinnedOffers = useMemo(() => offers.filter(isPinnedOffer), [offers]);
  const selectedOffer = useMemo(
    () => (selectedId == null ? null : (pinnedOffers.find(offer => offer.id === selectedId) ?? null)),
    [pinnedOffers, selectedId],
  );

  useEffect(() => {
    if (!map) {
      return undefined;
    }
    const markers = pinnedOffers.map(offer => {
      const element = document.createElement('button');
      element.type = 'button';
      element.className = 'offer-map__pin';
      element.setAttribute('data-cy', 'offer-map-pin');
      element.setAttribute('data-offer-id', String(offer.id));
      const localizedTitle = displayLocalized(offer.titleEn, offer.titleAr, locale).text;
      element.setAttribute('aria-label', translate('mfgBrowse.map.offerPin', { title: localizedTitle }) as string);
      const handleClick = () => setSelectedId(offer.id);
      element.addEventListener('click', handleClick);
      const marker = new Marker({ element }).setLngLat([offer.branchLongitude, offer.branchLatitude]).addTo(map);
      return { marker, element, handleClick };
    });
    return () => {
      markers.forEach(({ marker, element, handleClick }) => {
        element.removeEventListener('click', handleClick);
        marker.remove();
      });
    };
  }, [map, pinnedOffers, locale]);

  useEffect(() => {
    if (!map || !vehicle) {
      return undefined;
    }
    const element = document.createElement('div');
    const hasHeading = vehicle.heading != null;
    element.className = hasHeading ? 'offer-map__vehicle offer-map__vehicle--heading' : 'offer-map__vehicle';
    element.setAttribute('data-cy', 'offer-map-vehicle');
    element.setAttribute('role', 'img');
    element.setAttribute('aria-label', translate('mfgBrowse.map.vehicle') as string);
    const marker = new Marker({
      element,
      anchor: 'center',
      rotation: vehicle.heading ?? 0,
    })
      .setLngLat([vehicle.lon, vehicle.lat])
      .addTo(map);
    return () => {
      marker.remove();
    };
  }, [map, vehicle]);

  useEffect(() => {
    if (typeof navigator === 'undefined' || !navigator.geolocation || typeof navigator.geolocation.watchPosition !== 'function') {
      return undefined;
    }
    const geolocation = navigator.geolocation;
    let active = true;
    let watchId: number | null = null;
    try {
      watchId = geolocation.watchPosition(
        position => {
          if (!active) {
            return;
          }
          const rawHeading = position.coords.heading;
          const heading = typeof rawHeading === 'number' && Number.isFinite(rawHeading) ? rawHeading : null;
          setVehicle({ lat: position.coords.latitude, lon: position.coords.longitude, heading });
        },
        () => {
          if (!active) {
            return;
          }
          setVehicle(null);
        },
        { enableHighAccuracy: true, maximumAge: 30000, timeout: 15000 },
      );
    } catch {
      return undefined;
    }
    return () => {
      active = false;
      if (watchId != null && typeof geolocation.clearWatch === 'function') {
        geolocation.clearWatch(watchId);
      }
    };
  }, []);

  useEffect(() => {
    if (!map) {
      return;
    }
    const previousCentre = lastCentreRef.current;
    const centreChanged = previousCentre.lon !== centre.lon || previousCentre.lat !== centre.lat;
    const radiusChanged = lastRadiusRef.current !== radiusMetres;
    if (!centreChanged && !radiusChanged) {
      return;
    }
    lastCentreRef.current = centre;
    lastRadiusRef.current = radiusMetres;
    if (hasValidRadius(radiusMetres)) {
      map.fitBounds(radiusBounds(centre, radiusMetres), FIT_BOUNDS_OPTIONS);
      return;
    }
    if (centreChanged) {
      map.easeTo({ center: [centre.lon, centre.lat] });
    }
  }, [centre, map, radiusMetres]);

  useEffect(() => {
    if (!map || !hasValidRadius(radiusMetres)) {
      return undefined;
    }
    const feature = {
      type: 'Feature' as const,
      properties: {},
      geometry: {
        type: 'Polygon' as const,
        coordinates: [radiusCirclePolygon(centre, radiusMetres)],
      },
    };
    const drawRadius = () => {
      try {
        if (typeof map.addSource === 'function') {
          const existing = typeof map.getSource === 'function' ? (map.getSource(RADIUS_SOURCE_ID) as GeoJSONSource | undefined) : undefined;
          if (existing && typeof existing.setData === 'function') {
            existing.setData(feature);
          } else {
            map.addSource(RADIUS_SOURCE_ID, { type: 'geojson', data: feature });
          }
        }
        if (typeof map.addLayer === 'function') {
          const existingLayer = typeof map.getLayer === 'function' ? map.getLayer(RADIUS_LAYER_ID) : undefined;
          if (!existingLayer) {
            map.addLayer({
              id: RADIUS_LAYER_ID,
              type: 'fill',
              source: RADIUS_SOURCE_ID,
              paint: {
                'fill-color': '#8b5cf6',
                'fill-opacity': 0.12,
                'fill-outline-color': '#8b5cf6',
              },
            });
          }
        }
      } catch {
        // The radius overlay is optional; the map and pins remain usable without it.
      }
    };
    if (typeof map.isStyleLoaded === 'function' && !map.isStyleLoaded() && typeof map.on === 'function') {
      map.on('load', drawRadius);
      return () => {
        if (typeof map.off === 'function') {
          map.off('load', drawRadius);
        }
      };
    }
    drawRadius();
    return undefined;
  }, [map, centre.lat, centre.lon, radiusMetres]);

  useEffect(() => {
    const container = canvasRef.current;
    if (!container) {
      return undefined;
    }
    let instance: MapLibreMap;
    try {
      instance = new MapLibreMap({
        container,
        style: resolveMapStyle(resolveMapTilerKey()),
        center: [initialCentreRef.current.lon, initialCentreRef.current.lat],
        zoom: MAP_ZOOM,
      });
    } catch {
      setUnavailable(true);
      return undefined;
    }
    setMap(instance);
    return () => {
      instance.remove();
    };
  }, []);

  const selectedTitle = selectedOffer ? displayLocalized(selectedOffer.titleEn, selectedOffer.titleAr, locale).text : '';

  useEffect(() => {
    if (!selectedOffer) {
      return undefined;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setSelectedId(null);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [selectedOffer]);

  const handleRecenter = () => {
    if (!map) {
      return;
    }
    const target = vehicle ?? centre;
    map.easeTo({ center: [target.lon, target.lat] });
  };

  if (unavailable) {
    return (
      <div className="offer-map offer-map--unavailable" data-cy="offer-map">
        <div className="offer-map__unavailable" data-cy="offer-map-unavailable" role="status">
          {translate('mfgBrowse.map.unavailable') as string}
        </div>
      </div>
    );
  }

  return (
    <div className="offer-map" data-cy="offer-map">
      <div className="offer-map__canvas" data-cy="offer-map-canvas" ref={canvasRef} />
      <button
        type="button"
        className="btn btn-sm btn-light offer-map__recenter"
        data-cy="offer-map-recenter"
        aria-label={translate('mfgBrowse.map.recenter') as string}
        onClick={handleRecenter}
      >
        <span aria-hidden="true">&#9678;</span>
      </button>
      {selectedOffer ? (
        <div
          className="offer-map__popup"
          data-cy="offer-map-popup"
          role="dialog"
          aria-label={translate('mfgBrowse.map.offerPin', { title: selectedTitle }) as string}
        >
          <button
            type="button"
            className="btn btn-sm btn-light offer-map__popup-close"
            data-cy="offer-map-popup-close"
            aria-label={translate('mfgBrowse.map.close') as string}
            autoFocus
            onClick={() => setSelectedId(null)}
          >
            <span aria-hidden="true">&times;</span>
          </button>
          <div className="offer-map__popup-card">
            <ResultCard offer={selectedOffer} locale={locale} onOpen={onOpen} />
          </div>
        </div>
      ) : null}
    </div>
  );
};

export default OfferMap;
