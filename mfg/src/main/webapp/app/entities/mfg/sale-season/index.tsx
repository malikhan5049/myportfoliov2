import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import SaleSeason from './sale-season';
import SaleSeasonDeleteDialog from './sale-season-delete-dialog';
import SaleSeasonDetail from './sale-season-detail';
import SaleSeasonUpdate from './sale-season-update';

const SaleSeasonRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<SaleSeason />} />
    <Route path="new" element={<SaleSeasonUpdate />} />
    <Route path=":id">
      <Route index element={<SaleSeasonDetail />} />
      <Route path="edit" element={<SaleSeasonUpdate />} />
      <Route path="delete" element={<SaleSeasonDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default SaleSeasonRoutes;
