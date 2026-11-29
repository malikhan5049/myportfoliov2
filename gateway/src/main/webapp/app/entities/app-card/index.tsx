import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import AppCard from './app-card';
import AppCardDeleteDialog from './app-card-delete-dialog';
import AppCardDetail from './app-card-detail';
import AppCardUpdate from './app-card-update';

const AppCardRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<AppCard />} />
    <Route path="new" element={<AppCardUpdate />} />
    <Route path=":id">
      <Route index element={<AppCardDetail />} />
      <Route path="edit" element={<AppCardUpdate />} />
      <Route path="delete" element={<AppCardDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default AppCardRoutes;
