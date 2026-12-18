import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';

import { render, screen } from '@testing-library/react';

import { REDIRECT_URL } from 'app/shared/util/url-utils';

import Home from './home';

describe('Home', () => {
  const createLocationStub = () => {
    let navigatedTo: string | undefined;
    const stub = {
      origin: 'http://localhost:9005',
      pathname: '/',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9005/';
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
      <MemoryRouter initialEntries={['/']}>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/browse/*" element={<div>browse page</div>} />
        </Routes>
      </MemoryRouter>,
    );

  it('should redirect to the relative browse route when mounted at the root', async () => {
    renderHome();

    expect(await screen.findByText('browse page')).toBeTruthy();
  });

  it('should redirect to /mfg/browse when mounted under /mfg', async () => {
    render(
      <MemoryRouter initialEntries={['/mfg']}>
        <Routes>
          <Route path="/mfg" element={<Home />} />
          <Route path="/mfg/browse/*" element={<div>mfg browse page</div>} />
        </Routes>
      </MemoryRouter>,
    );

    expect(await screen.findByText('mfg browse page')).toBeTruthy();
  });

  it('should not reload when the stored redirect target is the page we are already on', () => {
    localStorage.setItem(REDIRECT_URL, '/');

    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('should still redirect when the stored target is a different page', () => {
    localStorage.setItem(REDIRECT_URL, '/admin/metrics');

    renderHome();

    expect(locationStub.navigatedTo()).toBe('http://localhost:9005/admin/metrics');
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('should do nothing when no redirect is stored', () => {
    renderHome();

    expect(locationStub.wasNavigated()).toBe(false);
  });
});
