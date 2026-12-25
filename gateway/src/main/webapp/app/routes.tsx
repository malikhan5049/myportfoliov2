import React, { Suspense } from 'react';
import { Route } from 'react-router';

import { loadRemote } from '@module-federation/runtime';

import EntitiesRoutes from 'app/entities/routes';
import LandingRoute from 'app/modules/landing/landing-route';
import LoginRedirect from 'app/modules/login/login-redirect';
import Logout from 'app/modules/login/logout';
import PrivateRoute from 'app/shared/auth/private-route';
import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';
import { Authority } from 'app/shared/jhipster/constants';
import type { MicroserviceName } from 'app/shared/layout/menus/active-service';

const loading = <div>loading ...</div>;

const Admin = React.lazy(() => import('app/modules/administration'));
const AuthorityRoutes = React.lazy(() => import('app/entities/authority'));

const BlogRoutes = React.lazy(() => loadRemote<any>('blog/entities-routes').catch(() => import('app/shared/error/error-loading')));

const StoreRoutes = React.lazy(() => loadRemote<any>('store/entities-routes').catch(() => import('app/shared/error/error-loading')));

const OrdersRoutes = React.lazy(() => loadRemote<any>('orders/entities-routes').catch(() => import('app/shared/error/error-loading')));

const PaymentsRoutes = React.lazy(() => loadRemote<any>('payments/entities-routes').catch(() => import('app/shared/error/error-loading')));

const MfgRoutes = React.lazy(() => loadRemote<any>('mfg/entities-routes').catch(() => import('app/shared/error/error-loading')));

const MfgBrowse = React.lazy(() => loadRemote<any>('mfg/browse').catch(() => import('app/shared/error/error-loading')));

const MfgPlan = React.lazy(() => loadRemote<any>('mfg/plan').catch(() => import('app/shared/error/error-loading')));

const MfgCalendar = React.lazy(() => loadRemote<any>('mfg/calendar').catch(() => import('app/shared/error/error-loading')));

const BlogLanding = React.lazy(() => loadRemote<any>('blog/landing').catch(() => import('app/shared/error/error-loading')));

const StoreLanding = React.lazy(() => loadRemote<any>('store/landing').catch(() => import('app/shared/error/error-loading')));

const OrdersLanding = React.lazy(() => loadRemote<any>('orders/landing').catch(() => import('app/shared/error/error-loading')));

const PaymentsLanding = React.lazy(() => loadRemote<any>('payments/landing').catch(() => import('app/shared/error/error-loading')));

const MfgLanding = React.lazy(() => loadRemote<any>('mfg/landing').catch(() => import('app/shared/error/error-loading')));

/**
 * Compile-time exhaustiveness guard: every `MicroserviceName` must map to a landing remote. The map
 * also supplies the route elements below, so a new service cannot be added to the union without
 * wiring its landing page. The route order below still keeps each exact `/<service>` landing route
 * before its `/<service>/*` splat.
 */
const landingRemotes = {
  blog: BlogLanding,
  store: StoreLanding,
  orders: OrdersLanding,
  payments: PaymentsLanding,
  mfg: MfgLanding,
} satisfies Record<MicroserviceName, unknown>;

const AppRoutes = () => {
  return (
    <div className="view-routes">
      <Suspense fallback={loading}>
        <ErrorBoundaryRoutes>
          <Route
            index
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <LandingRoute />
              </PrivateRoute>
            }
          />
          <Route path="logout" element={<Logout />} />
          <Route
            path="admin/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.ADMIN]}>
                <Admin />
              </PrivateRoute>
            }
          />
          <Route path="sign-in" element={<LoginRedirect />} />
          <Route
            path="authority/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.ADMIN]}>
                <AuthorityRoutes />
              </PrivateRoute>
            }
          />
          <Route
            path="blog"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <landingRemotes.blog />
              </PrivateRoute>
            }
          />
          <Route
            path="blog/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <BlogRoutes />
              </PrivateRoute>
            }
          />
          <Route
            path="store"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <landingRemotes.store />
              </PrivateRoute>
            }
          />
          <Route
            path="store/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <StoreRoutes />
              </PrivateRoute>
            }
          />
          <Route
            path="orders"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <landingRemotes.orders />
              </PrivateRoute>
            }
          />
          <Route
            path="orders/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <OrdersRoutes />
              </PrivateRoute>
            }
          />
          <Route
            path="payments"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <landingRemotes.payments />
              </PrivateRoute>
            }
          />
          <Route
            path="payments/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <PaymentsRoutes />
              </PrivateRoute>
            }
          />
          <Route path="mfg/browse/*" element={<MfgBrowse />} />
          <Route path="mfg/plan/*" element={<MfgPlan />} />
          <Route path="mfg/calendar/*" element={<MfgCalendar />} />
          <Route
            path="mfg"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <landingRemotes.mfg />
              </PrivateRoute>
            }
          />
          <Route
            path="mfg/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <MfgRoutes />
              </PrivateRoute>
            }
          />
          <Route
            path="*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <EntitiesRoutes />
              </PrivateRoute>
            }
          />
        </ErrorBoundaryRoutes>
      </Suspense>
    </div>
  );
};

export default AppRoutes;
