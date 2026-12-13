import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import PreferenceSignal from './preference-signal';
import PreferenceSignalDeleteDialog from './preference-signal-delete-dialog';
import PreferenceSignalDetail from './preference-signal-detail';
import PreferenceSignalUpdate from './preference-signal-update';

const PreferenceSignalRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<PreferenceSignal />} />
    <Route path="new" element={<PreferenceSignalUpdate />} />
    <Route path=":id">
      <Route index element={<PreferenceSignalDetail />} />
      <Route path="edit" element={<PreferenceSignalUpdate />} />
      <Route path="delete" element={<PreferenceSignalDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default PreferenceSignalRoutes;
