import React from 'react';

import { Link, MemoryRouter } from 'react-router';

import { render, cleanup, fireEvent, screen } from '@testing-library/react';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';

import initStore from 'app/config/store';
import { ServiceScopeProvider } from 'app/shared/layout/service-scope';

import globalI18n from '../../../i18n/en/global.json';

import DocumentTitle from './document-title';

describe('DocumentTitle', () => {
  const originalTitle = document.title;

  beforeAll(() => {
    TranslatorContext.registerTranslations('en', globalI18n);
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
  });

  beforeEach(() => {
    window.history.replaceState(null, '');
  });

  afterEach(() => {
    cleanup();
    document.title = originalTitle;
  });

  const renderAt = (pathname: string) =>
    render(
      <Provider store={initStore()}>
        <MemoryRouter initialEntries={[pathname]}>
          <ServiceScopeProvider>
            <DocumentTitle />
          </ServiceScopeProvider>
        </MemoryRouter>
      </Provider>,
    );

  const renderWithLink = (initialEntry: string, linkTo: string) =>
    render(
      <Provider store={initStore()}>
        <MemoryRouter initialEntries={[initialEntry]}>
          <ServiceScopeProvider>
            <DocumentTitle />
            <Link to={linkTo}>navigate-away</Link>
          </ServiceScopeProvider>
        </MemoryRouter>
      </Provider>,
    );

  it.each([
    ['/payments', 'Payments'],
    ['/payments/payment/new', 'Payments'],
    ['/orders', 'Orders'],
    ['/blog', 'Blog'],
    ['/store', 'Store'],
    ['/dashboard', 'Gateway'],
  ])('sets the document title for %s to "%s"', (pathname, expectedTitle) => {
    renderAt(pathname);

    expect(document.title).toBe(expectedTitle);
  });

  it.each([
    ['/admin/docs?service=blog', 'Blog'],
    ['/admin/docs', 'Gateway'],
    ['/admin/docs?service=store', 'Store'],
    ['/admin/docs?service=nope', 'Gateway'],
    ['/blog?service=store', 'Blog'],
  ])('sets the document title for %s to "%s"', (entry, expectedTitle) => {
    renderAt(entry);

    expect(document.title).toBe(expectedTitle);
  });

  // Regression: every microfrontend registers its whole i18n bundle on load, and react-jhipster merges
  // them with lodash/merge so the last registration wins. Before the fix the gateway route read
  // `global.title`, which a remote could overwrite with its own name.
  const registerForeignBundle = () => TranslatorContext.registerTranslations('en', { global: { title: 'Payments' } });

  it('keeps the gateway title on a gateway route when a microfrontend registers its bundle last', () => {
    registerForeignBundle();
    // The foreign bundle won the merge: the contested key now resolves to the remote's name.
    expect(TranslatorContext.context.translations.en.global.title).toBe('Payments');

    renderAt('/');

    expect(document.title).toBe('Gateway');
  });

  it('still resolves the service name on a service route when a microfrontend registers its bundle last', () => {
    registerForeignBundle();

    renderAt('/payments');

    expect(document.title).toBe('Payments');
  });

  it('keeps the gateway title after in-app navigation into a remote route', () => {
    renderWithLink('/', '/payments/payment/new');

    fireEvent.click(screen.getByText('navigate-away'));

    expect(document.title).toBe('Gateway');
  });

  it('keeps the gateway title after in-app navigation to the remote API docs page', () => {
    renderWithLink('/', '/admin/docs?service=blog');

    fireEvent.click(screen.getByText('navigate-away'));

    expect(document.title).toBe('Gateway');
  });

  it('keeps the gateway title when a gateway-origin tab reloads on a remote route', () => {
    window.history.replaceState({ idx: 0, gatewayScope: true }, '');

    renderAt('/payments');

    expect(document.title).toBe('Gateway');
  });

  it('still shows the service title when a direct-entry tab has unrelated history state', () => {
    window.history.replaceState({ idx: 0 }, '');

    renderAt('/payments');

    expect(document.title).toBe('Payments');
  });
});
