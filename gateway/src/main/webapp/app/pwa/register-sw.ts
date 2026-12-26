export type PwaCallbacks = {
  onNeedRefresh?: () => void;
  onOfflineReady?: () => void;
};

const getServiceWorkerContainer = (): ServiceWorkerContainer | undefined => {
  if (typeof navigator === 'undefined' || !navigator.serviceWorker) {
    return undefined;
  }
  return navigator.serviceWorker;
};

export const registerPwa = ({ onNeedRefresh, onOfflineReady }: PwaCallbacks = {}): (() => void) => {
  const container = getServiceWorkerContainer();
  if (!container) {
    return () => undefined;
  }

  let disposed = false;
  const cleanups: Array<() => void> = [];

  const handleRegistration = (registration: ServiceWorkerRegistration) => {
    if (registration.waiting) {
      onNeedRefresh?.();
      return;
    }

    const hadController = Boolean(container.controller);

    const watchInstalling = (worker: ServiceWorker | null | undefined) => {
      if (!worker) {
        return;
      }
      let announced = false;
      const handleStateChange = () => {
        if (announced) {
          return;
        }
        if (worker.state === 'installed' && container.controller) {
          announced = true;
          onNeedRefresh?.();
        } else if (worker.state === 'activated' && !hadController) {
          announced = true;
          onOfflineReady?.();
        }
      };
      worker.addEventListener('statechange', handleStateChange);
      cleanups.push(() => worker.removeEventListener('statechange', handleStateChange));
    };

    const handleUpdateFound = () => {
      watchInstalling(registration.installing);
    };
    registration.addEventListener('updatefound', handleUpdateFound);
    cleanups.push(() => registration.removeEventListener('updatefound', handleUpdateFound));
  };

  try {
    const registrationPromise = container.register('/sw.js');
    void Promise.resolve(registrationPromise)
      .then(registration => {
        if (!disposed) {
          handleRegistration(registration);
        }
      })
      .catch(() => undefined);
  } catch {
    // Registration failures must never break the application shell.
  }

  return () => {
    disposed = true;
    cleanups.splice(0).forEach(cleanup => cleanup());
  };
};

export const applyServiceWorkerUpdate = async (): Promise<void> => {
  const container = getServiceWorkerContainer();
  if (!container) {
    return;
  }

  let reloaded = false;

  const handleControllerChange = () => {
    reloadOnce();
  };

  const removeControllerChangeListener = () => {
    if (typeof container.removeEventListener === 'function') {
      container.removeEventListener('controllerchange', handleControllerChange);
    }
  };

  const reloadOnce = () => {
    if (reloaded) {
      return;
    }
    reloaded = true;
    removeControllerChangeListener();
    if (typeof globalThis.location?.reload === 'function') {
      globalThis.location.reload();
    }
  };

  let registration: ServiceWorkerRegistration | undefined;
  try {
    registration = typeof container.getRegistration === 'function' ? await container.getRegistration() : undefined;
  } catch {
    registration = undefined;
  }

  const waitingWorker = registration?.waiting;
  if (!waitingWorker) {
    reloadOnce();
    return;
  }

  if (typeof container.addEventListener === 'function') {
    container.addEventListener('controllerchange', handleControllerChange);
  }
  waitingWorker.postMessage({ type: 'SKIP_WAITING' });
};
