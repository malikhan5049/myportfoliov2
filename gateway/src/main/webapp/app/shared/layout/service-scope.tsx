import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { useLocation } from 'react-router';

import { ActiveService, getActiveService } from './menus/active-service';

/**
 * Marks the current `window.history` entry as belonging to a gateway-origin tab. It is written with
 * `history.replaceState` (never `pushState`), so a reload of a remote route restores the gateway scope
 * instead of inferring a remote one from the pathname. Direct-entry tabs never receive it.
 */
export const SERVICE_SCOPE_HISTORY_KEY = 'gatewayScope';

const hasWindowHistory = (): boolean => typeof window !== 'undefined' && !!window.history;

/**
 * True when the current history entry was stamped by a gateway-origin tab. Guarded for SSR and any
 * environment without a usable `history` object.
 */
export const isGatewayEntry = (): boolean => {
  if (!hasWindowHistory()) {
    return false;
  }
  const state = window.history.state;
  return !!state && state[SERVICE_SCOPE_HISTORY_KEY] === true;
};

/**
 * Stamp the current history entry as gateway-origin while keeping every existing key — notably the
 * `idx` react-router uses to tell pushes from pops. No-op without a usable `history` (SSR, jsdom).
 */
export const stampGatewayEntry = (): void => {
  if (!hasWindowHistory() || typeof window.history.replaceState !== 'function') {
    return;
  }
  const state = window.history.state ?? {};
  window.history.replaceState({ ...state, [SERVICE_SCOPE_HISTORY_KEY]: true }, '');
};

const ServiceScopeContext = createContext<ActiveService | undefined>(undefined);

export interface IServiceScopeProviderProps {
  children: React.ReactNode;
}

/**
 * Owns which application the current tab belongs to.
 *
 * A tab that boots on a gateway route (the landing page, the dashboard, any `/admin/*` page) is latched
 * to the gateway for as long as the tab lives: later in-app navigation into a microfrontend keeps the
 * gateway brand, Home link, menus and tab title. A tab opened directly on a remote route (new tab,
 * typed URL, `target="_blank"` app card) is scoped to that service. The latch lives in memory and is
 * mirrored onto the history entry so reloading a remote route in a gateway-origin tab stays gateway.
 */
export const ServiceScopeProvider = ({ children }: IServiceScopeProviderProps) => {
  const { pathname, search } = useLocation();
  const routeScope = getActiveService(pathname, search);
  const [gatewayLocked, setGatewayLocked] = useState<boolean>(() => isGatewayEntry() || routeScope === 'gateway');

  useEffect(() => {
    if (routeScope === 'gateway') {
      setGatewayLocked(true);
    }
  }, [routeScope]);

  const scope: ActiveService = gatewayLocked ? 'gateway' : routeScope;

  useEffect(() => {
    // Runs after every navigation and re-stamps even if react-router rebuilt the entry state on push.
    if (scope === 'gateway' && routeScope !== 'gateway') {
      stampGatewayEntry();
    }
  }, [scope, routeScope, pathname, search]);

  const value = useMemo(() => scope, [scope]);

  return <ServiceScopeContext.Provider value={value}>{children}</ServiceScopeContext.Provider>;
};

/**
 * The scope of the current tab. Defaults to the gateway when rendered outside the provider, which keeps
 * isolated component tests and error boundaries rendering gateway branding instead of throwing.
 */
export const useServiceScope = (): ActiveService => useContext(ServiceScopeContext) ?? 'gateway';
