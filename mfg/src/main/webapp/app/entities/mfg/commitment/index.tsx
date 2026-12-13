import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import Commitment from './commitment';
import CommitmentDeleteDialog from './commitment-delete-dialog';
import CommitmentDetail from './commitment-detail';
import CommitmentUpdate from './commitment-update';

const CommitmentRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<Commitment />} />
    <Route path="new" element={<CommitmentUpdate />} />
    <Route path=":id">
      <Route index element={<CommitmentDetail />} />
      <Route path="edit" element={<CommitmentUpdate />} />
      <Route path="delete" element={<CommitmentDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default CommitmentRoutes;
