import React, { useEffect, useMemo, useRef, useState } from 'react';
import { translate } from 'react-jhipster';
import { Map as MapLibreMap, Marker } from 'maplibre-gl';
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
}

type PinnedOffer = OfferSummary & { branchLatitude: number; branchLongitude: number };
type VehiclePosition = Coordinates & { heading: number | null };

const MAP_ZOOM = 12;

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

const isPinnedOffer = (offer: OfferSummary): offer is PinnedOffer =>
  offer.channel !== 'ONLINE' && offer.branchLatitude != null && offer.branchLongitude != null;

const resolveMapTilerKey = (): string => (typeof MAPTILER_KEY === 'string' ? MAPTILER_KEY : '');

export const OfferMap = ({ offers, centre, locale, onOpen }: OfferMapProps) => {
  const canvasRef = useRef<HTMLDivElement | null>(null);
  const initialCentreRef = useRef(centre);
  const lastCentreRef = useRef(centre);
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
    const previous = lastCentreRef.current;
    lastCentreRef.current = centre;
    if (previous.lon === centre.lon && previous.lat === centre.lat) {
      return;
    }
    if (map) {
      map.easeTo({ center: [centre.lon, centre.lat] });
    }
  }, [centre, map]);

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
