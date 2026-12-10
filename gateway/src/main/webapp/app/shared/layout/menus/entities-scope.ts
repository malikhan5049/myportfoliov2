import { useCallback, useEffect, useState } from 'react';

import { ActiveService, getActiveService } from './active-service';

export interface IEntitiesScope {
  scope: ActiveService;
  onMenuNavigation: () => void;
}

/**
 * The entities menu normally follows the route. Navigating out of a gateway route through the
 * gateway's own entities menu keeps the gateway scope, because that menu lists every service's
 * entities and the user stays in gateway context while browsing them. Visiting a gateway route
 * releases the scope again, and a page that was loaded directly (new tab, typed URL) never
 * inherits it because the flag is in-memory only.
 */
export const useEntitiesScope = (pathname: string): IEntitiesScope => {
  const routeScope = getActiveService(pathname);
  const [gatewayContext, setGatewayContext] = useState(false);

  useEffect(() => {
    if (routeScope === 'gateway') {
      setGatewayContext(false);
    }
  }, [routeScope]);

  const scope: ActiveService = gatewayContext ? 'gateway' : routeScope;

  const onMenuNavigation = useCallback(() => setGatewayContext(scope === 'gateway'), [scope]);

  return { scope, onMenuNavigation };
};
