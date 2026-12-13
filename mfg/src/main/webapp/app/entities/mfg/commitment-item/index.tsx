import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import CommitmentItem from './commitment-item';
import CommitmentItemDeleteDialog from './commitment-item-delete-dialog';
import CommitmentItemDetail from './commitment-item-detail';
import CommitmentItemUpdate from './commitment-item-update';

const CommitmentItemRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<CommitmentItem />} />
    <Route path="new" element={<CommitmentItemUpdate />} />
    <Route path=":id">
      <Route index element={<CommitmentItemDetail />} />
      <Route path="edit" element={<CommitmentItemUpdate />} />
      <Route path="delete" element={<CommitmentItemDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default CommitmentItemRoutes;
