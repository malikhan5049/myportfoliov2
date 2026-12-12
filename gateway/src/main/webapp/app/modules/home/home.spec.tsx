import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { Provider } from 'react-redux';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';

import getStore from 'app/config/store';
import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

import Home from './home';

describe('Home', () => {
  const createLocationStub = () => {
    let navigatedTo: string | undefined;
    const stub = {
      origin: 'http://localhost:9000',
      pathname: '/',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9000/';
      },
      set href(value: string) {
        navigatedTo = value;
      },
    };
    return {
      stub,
      wasNavigated: () => navigatedTo !== undefined,
      navigatedTo: () => navigatedTo,
    };
  };

  let locationStub: ReturnType<typeof createLocationStub>;

  beforeEach(() => {
    sessionStorage.clear();
    locationStub = createLocationStub();
    vi.stubGlobal('location', locationStub.stub);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    sessionStorage.clear();
  });

  const renderHome = () =>
    render(
      <Provider store={getStore()}>
        <MemoryRouter initialEntries={['/']}>
          <Home />
        </MemoryRouter>
      </Provider>,
    );

  it('should not reload when the stored redirect target is the page we are already on', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/');

    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('should still redirect when the stored target is a different page', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/admin/metrics');

    renderHome();

    expect(locationStub.navigatedTo()).toBe('http://localhost:9000/admin/metrics');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('should redirect to a stored microfrontend landing page', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');

    renderHome();

    expect(locationStub.navigatedTo()).toBe('http://localhost:9000/payments');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('should do nothing when no redirect is stored', () => {
    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
  });
});
