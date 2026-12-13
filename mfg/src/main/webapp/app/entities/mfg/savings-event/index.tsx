import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import SavingsEvent from './savings-event';
import SavingsEventDeleteDialog from './savings-event-delete-dialog';
import SavingsEventDetail from './savings-event-detail';
import SavingsEventUpdate from './savings-event-update';

const SavingsEventRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<SavingsEvent />} />
    <Route path="new" element={<SavingsEventUpdate />} />
    <Route path=":id">
      <Route index element={<SavingsEventDetail />} />
      <Route path="edit" element={<SavingsEventUpdate />} />
      <Route path="delete" element={<SavingsEventDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default SavingsEventRoutes;
