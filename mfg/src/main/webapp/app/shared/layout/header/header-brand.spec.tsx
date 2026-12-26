import { beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';
import { Provider } from 'react-redux';

import { ThemeProvider } from 'app/shared/theme/theme';

import initStore from 'app/config/store';

import Header from './header';

describe('Header brand icon', () => {
  let mountedContainer;

  const devProps = {
    isAuthenticated: true,
    isAdmin: true,
    currentLocale: 'en',
    ribbonEnv: 'dev',
    isInProduction: false,
    isOpenAPIEnabled: true,
  };

  const renderHeader = () => {
    const store = initStore();
    const { container } = render(
      <Provider store={store}>
        <MemoryRouter>
          <ThemeProvider>
            <Header {...devProps} />
          </ThemeProvider>
        </MemoryRouter>
      </Provider>,
    );
    mountedContainer = container;
  };

  beforeEach(() => {
    mountedContainer = undefined;
  });

  it('renders the brand icon with my-app-store-logo.png', () => {
    renderHeader();

    const brandImg = mountedContainer.querySelector('.brand-logo img');
    expect(brandImg).not.toBeNull();
    expect(brandImg.getAttribute('src')).toContain('my-app-store-logo.png');
  });

  it('does not render logo-jhipster.png as the brand icon', () => {
    renderHeader();

    const brandImg = mountedContainer.querySelector('.brand-logo img');
    expect(brandImg).not.toBeNull();
    expect(brandImg.getAttribute('src')).not.toContain('logo-jhipster.png');
  });
});
