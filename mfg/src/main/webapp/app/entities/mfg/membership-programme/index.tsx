import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import MembershipProgramme from './membership-programme';
import MembershipProgrammeDeleteDialog from './membership-programme-delete-dialog';
import MembershipProgrammeDetail from './membership-programme-detail';
import MembershipProgrammeUpdate from './membership-programme-update';

const MembershipProgrammeRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<MembershipProgramme />} />
    <Route path="new" element={<MembershipProgrammeUpdate />} />
    <Route path=":id">
      <Route index element={<MembershipProgrammeDetail />} />
      <Route path="edit" element={<MembershipProgrammeUpdate />} />
      <Route path="delete" element={<MembershipProgrammeDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default MembershipProgrammeRoutes;
