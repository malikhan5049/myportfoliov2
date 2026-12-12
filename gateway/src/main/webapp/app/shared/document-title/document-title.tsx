import { useLayoutEffect } from 'react';

import { translate } from 'react-jhipster';

import { useAppSelector } from 'app/config/store';
import { ActiveService, isMicroserviceName } from 'app/shared/layout/menus/active-service';
import { useServiceScope } from 'app/shared/layout/service-scope';

const translatedTitle = (key: string, fallback: string): string => {
  const title = translate(key);
  return typeof title === 'string' ? title : fallback;
};

const titleFor = (service: ActiveService): string => {
  if (isMicroserviceName(service)) {
    return translatedTitle(`global.service.${service}`, `${service.charAt(0).toUpperCase()}${service.slice(1)}`);
  }
  return translatedTitle('global.service.gateway', 'Gateway');
};

/**
 * Microfrontends are mounted inside the shell router, so their own `index.html` titles never apply.
 * The shell owns the browser tab title for every route and derives it from the tab's service scope, not
 * from the pathname: a gateway-origin tab that navigated into a microfrontend keeps the gateway title.
 * A tab opened directly on a remote route (or on `/admin/docs?service=blog`) shows that service's name.
 */
export const useDocumentTitle = (): void => {
  const service = useServiceScope();
  // Translations registered by microfrontends must be reflected in the tab title too.
  const localeChange = useAppSelector(state => state.locale.lastChange);

  useLayoutEffect(() => {
    document.title = titleFor(service);
  }, [service, localeChange]);
};

export const DocumentTitle = (): null => {
  useDocumentTitle();
  return null;
};

export default DocumentTitle;
