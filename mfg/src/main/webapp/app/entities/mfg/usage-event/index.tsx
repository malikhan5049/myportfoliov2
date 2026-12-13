import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import UsageEvent from './usage-event';
import UsageEventDeleteDialog from './usage-event-delete-dialog';
import UsageEventDetail from './usage-event-detail';
import UsageEventUpdate from './usage-event-update';

const UsageEventRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<UsageEvent />} />
    <Route path="new" element={<UsageEventUpdate />} />
    <Route path=":id">
      <Route index element={<UsageEventDetail />} />
      <Route path="edit" element={<UsageEventUpdate />} />
      <Route path="delete" element={<UsageEventDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default UsageEventRoutes;
