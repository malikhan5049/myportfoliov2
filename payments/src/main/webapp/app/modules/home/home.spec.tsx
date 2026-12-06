import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { Provider } from 'react-redux';
import { MemoryRouter } from 'react-router';

import { fireEvent, render, screen } from '@testing-library/react';

import getStore from 'app/config/store';
import { REDIRECT_URL } from 'app/shared/util/url-utils';

import Home from './home';

describe('Home', () => {
  const createLocationStub = () => {
    let navigatedTo: string | undefined;
    const stub = {
      origin: 'http://localhost:9004',
      pathname: '/',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9004/';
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
    localStorage.clear();
    locationStub = createLocationStub();
    vi.stubGlobal('location', locationStub.stub);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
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
    localStorage.setItem(REDIRECT_URL, '/');

    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('should still redirect when the stored target is a different page', () => {
    localStorage.setItem(REDIRECT_URL, '/admin/metrics');

    renderHome();

    expect(locationStub.navigatedTo()).toBe('http://localhost:9004/admin/metrics');
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('should do nothing when no redirect is stored', () => {
    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
  });

  it('should render the landing page with the service intro and quick links', () => {
    renderHome();

    expect(screen.getByTestId('payments-hero')).toBeTruthy();
    expect(screen.getByTestId('payments-overview-panel')).toBeTruthy();
    expect(screen.queryByTestId('payments-activity-panel')).toBeNull();

    const quickLinks = screen.getByTestId('payments-quick-links');
    expect(quickLinks.contains(screen.getByTestId('payments-quick-link-admin'))).toBe(true);
    expect(screen.getByTestId('payments-quick-link-admin').getAttribute('href')).toBe('/admin');
    expect(screen.getByTestId('payments-quick-link-docs').getAttribute('href')).toBe('/services/payments/swagger-ui/index.html');
  });

  it('should show the empty activity state instead of an entity feed', () => {
    renderHome();

    fireEvent.click(screen.getByTestId('payments-tab-activity'));

    expect(screen.getByTestId('payments-activity-panel')).toBeTruthy();
    expect(screen.getByTestId('payments-empty-state')).toBeTruthy();
    expect(screen.queryByTestId('payments-overview-panel')).toBeNull();
  });

  it('should switch back to the overview tab', () => {
    renderHome();

    fireEvent.click(screen.getByTestId('payments-tab-activity'));
    fireEvent.click(screen.getByTestId('payments-tab-overview'));

    expect(screen.getByTestId('payments-overview-panel')).toBeTruthy();
    expect(screen.queryByTestId('payments-activity-panel')).toBeNull();
  });
});
