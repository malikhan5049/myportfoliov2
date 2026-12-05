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

const loading = <div>loading ...</div>;

const Admin = React.lazy(() => import('app/modules/administration'));
const AuthorityRoutes = React.lazy(() => import('app/entities/authority'));

const BlogRoutes = React.lazy(() => loadRemote<any>('blog/entities-routes').catch(() => import('app/shared/error/error-loading')));

const StoreRoutes = React.lazy(() => loadRemote<any>('store/entities-routes').catch(() => import('app/shared/error/error-loading')));

const OrdersRoutes = React.lazy(() => loadRemote<any>('orders/entities-routes').catch(() => import('app/shared/error/error-loading')));

const PaymentsRoutes = React.lazy(() => loadRemote<any>('payments/entities-routes').catch(() => import('app/shared/error/error-loading')));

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
            path="blog/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <BlogRoutes />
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
            path="orders/*"
            element={
              <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
                <OrdersRoutes />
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
