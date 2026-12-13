import React from 'react';

import { registerRemotes } from '@module-federation/runtime';
import { createRoot } from 'react-dom/client';
import { Provider } from 'react-redux';
import { bindActionCreators } from 'redux';

registerRemotes([
  {
    name: 'blog',
    entry: '/services/blog/mf-manifest.json',
  },
  {
    name: 'store',
    entry: '/services/store/mf-manifest.json',
  },
  {
    name: 'orders',
    entry: '/services/orders/mf-manifest.json',
  },
  {
    name: 'payments',
    entry: '/services/payments/mf-manifest.json',
  },
  {
    name: 'mfg',
    entry: '/services/mfg/mf-manifest.json',
  },
]);

import AppComponent from 'app/app';
import setupAxiosInterceptors from 'app/config/axios-interceptor';
import { loadIcons } from 'app/config/icon-loader';
import getStore from 'app/config/store';
import { registerLocale } from 'app/config/translation';
import ErrorBoundary from 'app/shared/error/error-boundary';
import { clearAuthentication } from 'app/shared/reducers/authentication';
import { ThemeProvider } from 'app/shared/theme/theme';

const store = getStore();
// Load the translations before rendering.
await registerLocale(store);

const actions = bindActionCreators({ clearAuthentication }, store.dispatch);
setupAxiosInterceptors(() => actions.clearAuthentication('login.error.unauthorized'));

loadIcons();

const rootEl = document.getElementById('root');
const root = createRoot(rootEl!);

root.render(
  <ErrorBoundary>
    <Provider store={store}>
      <ThemeProvider>
        <AppComponent />
      </ThemeProvider>
    </Provider>
  </ErrorBoundary>,
);
