import React, { useEffect, useState } from 'react';
import { translate } from 'react-jhipster';

import { applyServiceWorkerUpdate, registerPwa } from './register-sw';

/**
 * Non-intrusive banner for the manual service-worker update flow and first-install offline
 * readiness. Mounted once in the gateway app root.
 */
export const PwaUpdatePrompt = () => {
  const [needRefresh, setNeedRefresh] = useState(false);
  const [offlineReady, setOfflineReady] = useState(false);

  useEffect(
    () =>
      registerPwa({
        onNeedRefresh: () => setNeedRefresh(true),
        onOfflineReady: () => setOfflineReady(true),
      }),
    [],
  );

  if (needRefresh) {
    return (
      <div role="status" className="pwa-update-prompt p-2" data-cy="pwa-update-prompt">
        <span>{translate('global.pwa.updateAvailable')}</span>{' '}
        <button
          type="button"
          className="btn btn-sm btn-primary ms-2"
          data-cy="pwa-update"
          onClick={() => {
            void applyServiceWorkerUpdate();
          }}
        >
          {translate('global.pwa.updateNow')}
        </button>{' '}
        <button type="button" className="btn btn-sm btn-outline-secondary ms-2" data-cy="pwa-dismiss" onClick={() => setNeedRefresh(false)}>
          {translate('global.pwa.later')}
        </button>
      </div>
    );
  }

  if (offlineReady) {
    return (
      <div role="status" className="pwa-update-prompt p-2" data-cy="pwa-offline-ready">
        <span>{translate('global.pwa.offlineReady')}</span>{' '}
        <button
          type="button"
          className="btn btn-sm btn-outline-secondary ms-2"
          data-cy="pwa-dismiss"
          onClick={() => setOfflineReady(false)}
        >
          {translate('global.pwa.later')}
        </button>
      </div>
    );
  }

  return null;
};

export default PwaUpdatePrompt;
