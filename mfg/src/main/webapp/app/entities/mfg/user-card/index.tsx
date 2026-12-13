import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import UserCard from './user-card';
import UserCardDeleteDialog from './user-card-delete-dialog';
import UserCardDetail from './user-card-detail';
import UserCardUpdate from './user-card-update';

const UserCardRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<UserCard />} />
    <Route path="new" element={<UserCardUpdate />} />
    <Route path=":id">
      <Route index element={<UserCardDetail />} />
      <Route path="edit" element={<UserCardUpdate />} />
      <Route path="delete" element={<UserCardDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default UserCardRoutes;
