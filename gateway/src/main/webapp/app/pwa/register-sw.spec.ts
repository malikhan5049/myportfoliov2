import { afterEach, describe, expect, it, vi } from 'vitest';

import { applyServiceWorkerUpdate, registerPwa } from './register-sw';

class FakeWorker extends EventTarget {
  state: ServiceWorkerState = 'installing';
  postMessage = vi.fn();

  transitionTo(state: ServiceWorkerState) {
    this.state = state;
    this.dispatchEvent(new Event('statechange'));
  }
}

class FakeRegistration extends EventTarget {
  waiting: FakeWorker | null = null;
  installing: FakeWorker | null = null;
  active: FakeWorker | null = null;

  install(worker: FakeWorker) {
    this.installing = worker;
    this.dispatchEvent(new Event('updatefound'));
  }
}

class FakeContainer extends EventTarget {
  controller: FakeWorker | null = null;
  register = vi.fn();
  getRegistration = vi.fn();

  constructor(registration: FakeRegistration) {
    super();
    this.register.mockResolvedValue(registration);
    this.getRegistration.mockResolvedValue(registration);
  }
}

const flushPromises = async () => {
  await Promise.resolve();
  await Promise.resolve();
};

describe('registerPwa', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('registers /sw.js and reports nothing without a waiting worker or update', async () => {
    const registration = new FakeRegistration();
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();
    const onOfflineReady = vi.fn();

    const unsubscribe = registerPwa({ onNeedRefresh, onOfflineReady });
    await flushPromises();

    expect(container.register).toHaveBeenCalledWith('/sw.js');
    expect(onNeedRefresh).not.toHaveBeenCalled();
    expect(onOfflineReady).not.toHaveBeenCalled();
    unsubscribe();
  });

  it('reports an already-waiting worker as a refresh', async () => {
    const registration = new FakeRegistration();
    registration.waiting = new FakeWorker();
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();

    registerPwa({ onNeedRefresh });
    await flushPromises();

    expect(onNeedRefresh).toHaveBeenCalledTimes(1);
  });

  it('reports a newly installed worker as a refresh when a controller already exists', async () => {
    const registration = new FakeRegistration();
    const container = new FakeContainer(registration);
    container.controller = new FakeWorker();
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();
    const onOfflineReady = vi.fn();

    registerPwa({ onNeedRefresh, onOfflineReady });
    await flushPromises();

    const installing = new FakeWorker();
    registration.install(installing);
    installing.transitionTo('installed');

    expect(onNeedRefresh).toHaveBeenCalledTimes(1);
    expect(onOfflineReady).not.toHaveBeenCalled();
  });

  it('reports first install activation as offline ready', async () => {
    const registration = new FakeRegistration();
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();
    const onOfflineReady = vi.fn();

    registerPwa({ onNeedRefresh, onOfflineReady });
    await flushPromises();

    const installing = new FakeWorker();
    registration.install(installing);
    installing.transitionTo('installed');
    expect(onOfflineReady).not.toHaveBeenCalled();

    installing.transitionTo('activated');
    expect(onOfflineReady).toHaveBeenCalledTimes(1);
    expect(onNeedRefresh).not.toHaveBeenCalled();
  });

  it('stops reporting after the returned unsubscribe runs', async () => {
    const registration = new FakeRegistration();
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();
    const onOfflineReady = vi.fn();

    const unsubscribe = registerPwa({ onNeedRefresh, onOfflineReady });
    await flushPromises();
    unsubscribe();

    const installing = new FakeWorker();
    registration.install(installing);
    installing.transitionTo('installed');
    installing.transitionTo('activated');

    expect(onNeedRefresh).not.toHaveBeenCalled();
    expect(onOfflineReady).not.toHaveBeenCalled();
  });

  it('ignores registration failures', async () => {
    const container = new FakeContainer(new FakeRegistration());
    container.register.mockRejectedValue(new Error('registration failed'));
    vi.stubGlobal('navigator', { serviceWorker: container });
    const onNeedRefresh = vi.fn();

    expect(() => registerPwa({ onNeedRefresh })).not.toThrow();
    await flushPromises();

    expect(onNeedRefresh).not.toHaveBeenCalled();
  });

  it('is a no-op when serviceWorker is unavailable', async () => {
    vi.stubGlobal('navigator', {});
    const onNeedRefresh = vi.fn();

    const unsubscribe = registerPwa({ onNeedRefresh });
    expect(() => unsubscribe()).not.toThrow();
    await flushPromises();

    expect(onNeedRefresh).not.toHaveBeenCalled();
  });
});

describe('applyServiceWorkerUpdate', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('posts SKIP_WAITING to the waiting worker and reloads once on controllerchange', async () => {
    const registration = new FakeRegistration();
    const waiting = new FakeWorker();
    registration.waiting = waiting;
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const reload = vi.fn();
    vi.stubGlobal('location', { reload });

    await applyServiceWorkerUpdate();

    expect(waiting.postMessage).toHaveBeenCalledWith({ type: 'SKIP_WAITING' });
    expect(reload).not.toHaveBeenCalled();

    container.dispatchEvent(new Event('controllerchange'));
    container.dispatchEvent(new Event('controllerchange'));

    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('reloads immediately when there is no waiting worker', async () => {
    const registration = new FakeRegistration();
    const container = new FakeContainer(registration);
    vi.stubGlobal('navigator', { serviceWorker: container });
    const reload = vi.fn();
    vi.stubGlobal('location', { reload });

    await applyServiceWorkerUpdate();

    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('reloads when registration lookup fails', async () => {
    const container = new FakeContainer(new FakeRegistration());
    container.getRegistration.mockRejectedValue(new Error('unavailable'));
    vi.stubGlobal('navigator', { serviceWorker: container });
    const reload = vi.fn();
    vi.stubGlobal('location', { reload });

    await expect(applyServiceWorkerUpdate()).resolves.toBeUndefined();
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('is a no-op when serviceWorker is unavailable', async () => {
    vi.stubGlobal('navigator', {});
    const reload = vi.fn();
    vi.stubGlobal('location', { reload });

    await expect(applyServiceWorkerUpdate()).resolves.toBeUndefined();
    expect(reload).not.toHaveBeenCalled();
  });
});
